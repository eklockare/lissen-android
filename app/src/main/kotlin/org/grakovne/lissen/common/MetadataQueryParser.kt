package org.grakovne.lissen.common

import org.grakovne.lissen.domain.Book

/**
 * Recursive-descent parser for the library metadata query box, e.g.
 * `mood=sad AND mood=tense AND (genre=fiction OR genre=mystery)`.
 *
 * Grammar (NOT binds tightest, then AND, then OR; parentheses override):
 *   orExpr  := andExpr (OR andExpr)*
 *   andExpr := unary (AND unary)*
 *   unary   := NOT unary | primary
 *   primary := '(' orExpr ')' | term
 *   term    := property '=' value   (value bare or "double quoted"; matched against tag slugs, case-insensitive)
 *
 * Properties: mood, genre, cw (alias contentwarning). Keywords AND/OR/NOT are case-insensitive.
 * No eval() of raw input: the query is parsed into a small AST and evaluated against a book's tags.
 *
 * Deliberately dependency-free: exp4j has no `property=value` syntax (no `=` operator, equality lives in
 * an extras artifact), so supporting it would mean writing this same tokenizer anyway to rewrite terms
 * into boolean variables — plus a new runtime dependency and R8 keep rules. Not worth it at this size.
 */
object MetadataQueryParser {
  sealed interface Expression {
    fun evaluate(book: Book): Boolean

    data class Term(
      val group: MetadataFilterGroup,
      val valueSlug: String,
    ) : Expression {
      override fun evaluate(book: Book): Boolean = book.tagsOf(group).any { it.toTagSlug() == valueSlug }
    }

    data class Not(
      val expression: Expression,
    ) : Expression {
      override fun evaluate(book: Book): Boolean = !expression.evaluate(book)
    }

    data class And(
      val left: Expression,
      val right: Expression,
    ) : Expression {
      override fun evaluate(book: Book): Boolean = left.evaluate(book) && right.evaluate(book)
    }

    data class Or(
      val left: Expression,
      val right: Expression,
    ) : Expression {
      override fun evaluate(book: Book): Boolean = left.evaluate(book) || right.evaluate(book)
    }
  }

  sealed interface ParseResult

  /** [expression] is null for a blank query, which matches everything. */
  data class Valid(
    val expression: Expression?,
  ) : ParseResult

  data class Invalid(
    val error: String,
  ) : ParseResult

  fun parse(input: String): ParseResult {
    val tokens = tokenize(input)
    if (tokens.error != null) return Invalid(tokens.error)
    if (tokens.value.isEmpty()) return Valid(null)

    val parser = Parser(tokens.value)
    val expression = parser.parseOr() ?: return Invalid(parser.error)
    if (!parser.atEnd()) return Invalid("unexpected ${parser.peek()}")

    return Valid(expression)
  }

  sealed interface FilterStateResult {
    data class Invalid(
      val error: String,
    ) : FilterStateResult

    /**
     * Chip selections the expression stands for, plus the top-level operator. [selections] is
     * empty for a blank query and for valid but non-chip-representable input (e.g. NOT), which
     * stays a free-form query string.
     */
    data class Valid(
      val selections: List<MetadataGroupSelection>,
      val groupsOperator: MetadataFilterOperator,
    ) : FilterStateResult
  }

  /**
   * The other direction of the chip<->query sync: parses a query string back into chip selections.
   * A term's group operator is the operator of the nearest enclosing AND/OR joining it to its
   * sibling; the groups operator is the root operator. If one group's terms are joined by
   * different operators (or NOT is involved), the expression is not chip-representable and
   * [FilterStateResult.Valid] comes back with empty selections so the text itself stays the filter.
   */
  fun parseToFilterState(input: String): FilterStateResult =
    when (val parsed = parse(input)) {
      is Invalid -> {
        FilterStateResult.Invalid(parsed.error)
      }

      is Valid -> {
        val expression = parsed.expression
        if (expression == null) return FilterStateResult.Valid(emptyList(), MetadataFilterOperator.AND)

        val converted = convertToSelections(expression)
        if (converted == null) {
          FilterStateResult.Valid(emptyList(), MetadataFilterOperator.AND)
        } else {
          FilterStateResult.Valid(converted.second, converted.first)
        }
      }
    }

  private fun convertToSelections(expression: Expression): Pair<MetadataFilterOperator, List<MetadataGroupSelection>>? {
    val rootOperator =
      when (expression) {
        is Expression.And -> MetadataFilterOperator.AND
        is Expression.Or -> MetadataFilterOperator.OR
        else -> MetadataFilterOperator.AND
      }

    // group -> (operator joining its terms, slugs); null operator means "not seen yet"
    val perGroup = linkedMapOf<MetadataFilterGroup, Pair<MetadataFilterOperator?, MutableSet<String>>>()

    fun walk(
      expr: Expression,
      joiner: MetadataFilterOperator?,
    ): Boolean =
      when (expr) {
        is Expression.And -> {
          walk(expr.left, MetadataFilterOperator.AND) && walk(expr.right, MetadataFilterOperator.AND)
        }

        is Expression.Or -> {
          walk(expr.left, MetadataFilterOperator.OR) && walk(expr.right, MetadataFilterOperator.OR)
        }

        is Expression.Not -> {
          false
        }

        is Expression.Term -> {
          val effectiveJoiner = joiner ?: expr.group.defaultOperator
          val entry = perGroup.getOrPut(expr.group) { effectiveJoiner to mutableSetOf() }
          if (entry.first != effectiveJoiner) {
            false
          } else {
            entry.second += expr.valueSlug
            true
          }
        }
      }

    if (!walk(expression, null)) return null

    val selections =
      MetadataFilterGroup.entries.mapNotNull { group ->
        perGroup[group]?.let { (operator, slugs) ->
          // A lone term serializes plainly (its operator is not representable in the text), so
          // canonicalize single-value groups to the default operator; the operator makes no
          // difference for one value, and this keeps the chips->text->chips round-trip stable.
          val effectiveOperator = if (slugs.size == 1) group.defaultOperator else operator ?: group.defaultOperator
          MetadataGroupSelection(group, slugs.toSet(), effectiveOperator)
        }
      }

    return rootOperator to selections
  }

  private sealed interface Token {
    data object LeftParen : Token

    data object RightParen : Token

    data object And : Token

    data object Or : Token

    data object Not : Token

    data class Term(
      val group: MetadataFilterGroup,
      val valueSlug: String,
      val rawValue: String,
    ) : Token
  }

  private class TokenizeResult(
    val value: List<Token>,
    val error: String?,
  )

  private fun tokenize(input: String): TokenizeResult {
    val tokens = mutableListOf<Token>()
    var i = 0

    while (i < input.length) {
      val c = input[i]
      when {
        c.isWhitespace() -> {
          i++
        }

        c == '(' -> {
          tokens += Token.LeftParen
          i++
        }

        c == ')' -> {
          tokens += Token.RightParen
          i++
        }

        else -> {
          // A bare word runs until whitespace or a parenthesis; double quotes inside it (only valid
          // as the value of property="...") may contain spaces and are inlined without the quotes.
          val word = StringBuilder()
          while (i < input.length) {
            val c = input[i]
            if (c.isWhitespace() || c == '(' || c == ')') break
            if (c == '"') {
              val end = input.indexOf('"', i + 1)
              if (end == -1) return TokenizeResult(tokens, "unterminated quoted value")
              word.append(input, i + 1, end)
              i = end + 1
              continue
            }
            word.append(c)
            i++
          }
          val token = wordToken(word.toString())
          if (token.error != null) return TokenizeResult(tokens, token.error)
          tokens += token.value
        }
      }
    }

    return TokenizeResult(tokens, null)
  }

  private class WordResult(
    val value: Token,
    val error: String?,
  )

  /** A bare word is an operator keyword, or a `property=value` term. Anything else is invalid. */
  private fun wordToken(word: String): WordResult {
    when (word.uppercase()) {
      "AND" -> return WordResult(Token.And, null)
      "OR" -> return WordResult(Token.Or, null)
      "NOT" -> return WordResult(Token.Not, null)
    }

    val eq = word.indexOf('=')
    if (eq <= 0) {
      return WordResult(Token.And, "expected property=value or AND/OR/NOT, got '$word'")
    }

    val property = word.substring(0, eq)
    val value = word.substring(eq + 1)
    if (value.isEmpty()) return WordResult(Token.And, "missing value after '$property='")

    val group = MetadataFilterGroup.fromPropertyName(property)
    if (group == null) return WordResult(Token.And, "unknown property '$property' (use mood, genre or cw)")

    return WordResult(Token.Term(group, value.toTagSlug(), value), null)
  }

  private class Parser(
    private val tokens: List<Token>,
  ) {
    var error: String = ""
    private var pos = 0

    fun atEnd(): Boolean = pos >= tokens.size

    fun peek(): String =
      when (val token = tokens.getOrNull(pos)) {
        null -> "end of query"
        Token.LeftParen -> "'('"
        Token.RightParen -> "')'"
        Token.And -> "AND"
        Token.Or -> "OR"
        Token.Not -> "NOT"
        is Token.Term -> "${token.group.propertyNames.first()}=${token.rawValue}"
      }

    private fun consume() {
      if (pos < tokens.size) pos++
    }

    fun parseOr(): Expression? {
      var left = parseAnd() ?: return null
      while (peekIs<Token.Or>()) {
        consume()
        val right = parseAnd() ?: return null
        left = Expression.Or(left, right)
      }
      return left
    }

    private fun parseAnd(): Expression? {
      var left = parseUnary() ?: return null
      while (peekIs<Token.And>()) {
        consume()
        val right = parseUnary() ?: return null
        left = Expression.And(left, right)
      }
      return left
    }

    private fun parseUnary(): Expression? {
      if (peekIs<Token.Not>()) {
        consume()
        val inner = parseUnary() ?: return null
        return Expression.Not(inner)
      }
      return parsePrimary()
    }

    private fun parsePrimary(): Expression? =
      when (val token = tokens.getOrNull(pos)) {
        Token.LeftParen -> {
          consume()
          val inner = parseOr() ?: return null
          if (!peekIs<Token.RightParen>()) {
            error = "expected ')' but found ${peek()}"
            return null
          }
          consume()
          inner
        }

        is Token.Term -> {
          consume()
          Expression.Term(token.group, token.valueSlug)
        }

        Token.RightParen -> {
          error = "unexpected ')'"
          null
        }

        Token.And, Token.Or -> {
          error = "expected a term or '(' but found ${peek()}"
          null
        }

        Token.Not -> {
          error = "unexpected NOT"
          null
        }

        null -> {
          error = "unexpected end of query"
          null
        }
      }

    private inline fun <reified T : Token> peekIs(): Boolean = tokens.getOrNull(pos) is T
  }
}
