package dev.krach.blocks.model

/** Every block type known to the editor. Referenced by the interpreter and the code generator. */
object BlockTypes {
    // Events
    const val ON_START = "on_start"

    // Control
    const val REPEAT = "repeat"
    const val WHILE = "while"
    const val FOR_RANGE = "for_range"
    const val FOR_EACH = "for_each"
    const val IF = "if"
    const val IF_ELSE = "if_else"
    const val WAIT = "wait"
    const val BREAK = "break"
    const val CONTINUE = "continue"
    const val STOP = "stop"

    // Output
    const val PRINTLN = "println"
    const val PRINT = "print"
    const val CLEAR_OUTPUT = "clear_output"
    const val ASK = "ask"
    const val ANSWER = "answer"

    // Variables
    const val VAR_SET = "var_set"
    const val VAR_CHANGE = "var_change"
    const val VAR_GET = "var_get"

    // Lists
    const val LIST_ADD = "list_add"
    const val LIST_SET = "list_set"
    const val LIST_REMOVE = "list_remove"
    const val LIST_CLEAR = "list_clear"
    const val LIST_GET = "list_get"
    const val LIST_LENGTH = "list_length"
    const val LIST_INDEX_OF = "list_index_of"
    const val LIST_CONTAINS = "list_contains"

    // Math
    const val NUMBER = "number"
    const val ADD = "add"
    const val SUB = "sub"
    const val MUL = "mul"
    const val DIV = "div"
    const val MOD = "mod"
    const val POW = "pow"
    const val MATH_FN = "math_fn"
    const val MIN_MAX = "min_max"
    const val RANDOM = "random"

    // Logic
    const val COMPARE = "compare"
    const val AND = "and"
    const val OR = "or"
    const val NOT = "not"
    const val BOOL = "bool"

    // Text
    const val TEXT = "text"
    const val TEXT_JOIN = "text_join"
    const val TEXT_LENGTH = "text_length"
    const val TEXT_CHAR_AT = "text_char_at"
    const val TEXT_SUB = "text_sub"
    const val TEXT_CASE = "text_case"
    const val TEXT_CONTAINS = "text_contains"
    const val TEXT_SPLIT = "text_split"
    const val TO_NUMBER = "to_number"

    // Functions
    const val FUN_DEF = "fun_def"
    const val CALL = "call"
    const val CALL_VALUE = "call_value"
    const val RETURN = "return"

    // Web (client)
    const val WEB_GET = "web_get"
    const val WEB_POST = "web_post"
    const val WEB_STATUS = "web_status"
    const val JSON_FIELD = "json_field"

    // Web (server)
    const val SERVER_START = "server_start"
    const val SERVER_ROUTE = "server_route"
    const val SERVER_RESPOND = "server_respond"
    const val SERVER_RESPOND_STATUS = "server_respond_status"
    const val REQUEST_PATH = "request_path"
    const val REQUEST_QUERY = "request_query"
    const val REQUEST_BODY = "request_body"

    // Screen
    const val UI_SCREEN = "ui_screen"
    const val UI_COLUMN = "ui_column"
    const val UI_ROW = "ui_row"
    const val UI_TEXT = "ui_text"
    const val UI_HEADING = "ui_heading"
    const val UI_BUTTON = "ui_button"
    const val UI_INPUT = "ui_input"
    const val UI_SPACE = "ui_space"
}

object Catalog {
    /** Comparison operators, stored as the symbol the user sees. */
    val COMPARE_OPS = listOf("=", "≠", "<", ">", "≤", "≥")

    val MATH_FUNCTIONS =
        listOf("abs", "sqrt", "round", "floor", "ceil", "sign", "sin", "cos", "tan", "ln", "log10", "exp")

    val TEXT_CASES = listOf("UPPERCASE", "lowercase", "Capitalized", "trimmed")

    val HTTP_METHODS = listOf("GET", "POST")

    val specs: List<BlockSpec> = buildList {
        // ---------------------------------------------------------------- events
        add(
            BlockSpec(
                type = BlockTypes.ON_START,
                category = Category.EVENTS,
                shape = Shape.HAT,
                parts = listOf(Part.Label("when program starts")),
                help = "Everything under this block runs when you press Run.",
            ),
        )

        // --------------------------------------------------------------- control
        add(
            BlockSpec(
                BlockTypes.REPEAT, Category.CONTROL, Shape.STACK,
                listOf(
                    Part.Label("repeat"),
                    Part.Slot(Slots.TIMES, SlotType.NUMBER, "10"),
                    Part.Label("times"),
                    Part.Body(Bodies.DO),
                ),
                help = "Runs the blocks inside a fixed number of times.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.WHILE, Category.CONTROL, Shape.STACK,
                listOf(
                    Part.Label("repeat while"),
                    Part.Slot(Slots.COND, SlotType.BOOLEAN, editable = false),
                    Part.Body(Bodies.DO),
                ),
                help = "Keeps running the blocks inside for as long as the condition is true.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.FOR_RANGE, Category.CONTROL, Shape.STACK,
                listOf(
                    Part.Label("for"),
                    Part.Field(Fields.VAR, FieldKind.VARIABLE, "count"),
                    Part.Label("from"),
                    Part.Slot(Slots.FROM, SlotType.NUMBER, "1"),
                    Part.Label("to"),
                    Part.Slot(Slots.TO, SlotType.NUMBER, "10"),
                    Part.Body(Bodies.DO),
                ),
                help = "Counts a variable up from one number to another.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.FOR_EACH, Category.CONTROL, Shape.STACK,
                listOf(
                    Part.Label("for each"),
                    Part.Field(Fields.VAR, FieldKind.VARIABLE, "count"),
                    Part.Label("in list"),
                    Part.Field(Fields.LIST, FieldKind.LIST_NAME, "items"),
                    Part.Body(Bodies.DO),
                ),
                help = "Runs the blocks inside once for every item in a list.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.IF, Category.CONTROL, Shape.STACK,
                listOf(
                    Part.Label("if"),
                    Part.Slot(Slots.COND, SlotType.BOOLEAN, editable = false),
                    Part.Label("then"),
                    Part.Body(Bodies.THEN),
                ),
                help = "Runs the blocks inside only when the condition is true.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.IF_ELSE, Category.CONTROL, Shape.STACK,
                listOf(
                    Part.Label("if"),
                    Part.Slot(Slots.COND, SlotType.BOOLEAN, editable = false),
                    Part.Label("then"),
                    Part.Body(Bodies.THEN),
                    Part.Label("else"),
                    Part.Body(Bodies.ELSE),
                ),
                help = "Picks one of two groups of blocks.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.WAIT, Category.CONTROL, Shape.STACK,
                listOf(
                    Part.Label("wait"),
                    Part.Slot(Slots.SECONDS, SlotType.NUMBER, "1"),
                    Part.Label("seconds"),
                ),
                help = "Pauses before running the next block.",
            ),
        )
        add(BlockSpec(BlockTypes.BREAK, Category.CONTROL, Shape.CAP, listOf(Part.Label("break out of loop"))))
        add(BlockSpec(BlockTypes.CONTINUE, Category.CONTROL, Shape.CAP, listOf(Part.Label("next loop turn"))))
        add(BlockSpec(BlockTypes.STOP, Category.CONTROL, Shape.CAP, listOf(Part.Label("stop program"))))

        // ---------------------------------------------------------------- output
        add(
            BlockSpec(
                BlockTypes.PRINTLN, Category.OUTPUT, Shape.STACK,
                listOf(Part.Label("println"), Part.Slot(Slots.MESSAGE, SlotType.ANY, "Hello!")),
                help = "Writes a line to the console.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.PRINT, Category.OUTPUT, Shape.STACK,
                listOf(Part.Label("print"), Part.Slot(Slots.MESSAGE, SlotType.ANY, "Hello")),
                help = "Writes to the console without starting a new line.",
            ),
        )
        add(BlockSpec(BlockTypes.CLEAR_OUTPUT, Category.OUTPUT, Shape.STACK, listOf(Part.Label("clear console"))))
        add(
            BlockSpec(
                BlockTypes.ASK, Category.OUTPUT, Shape.STACK,
                listOf(
                    Part.Label("ask"),
                    Part.Slot(Slots.PROMPT, SlotType.TEXT, "What is your name?"),
                    Part.Label("and wait"),
                ),
                help = "Asks the person running the program a question. The reply lands in `answer`.",
            ),
        )
        add(BlockSpec(BlockTypes.ANSWER, Category.OUTPUT, Shape.VALUE, listOf(Part.Label("answer"))))

        // ------------------------------------------------------------- variables
        add(
            BlockSpec(
                BlockTypes.VAR_SET, Category.VARIABLES, Shape.STACK,
                listOf(
                    Part.Label("set"),
                    Part.Field(Fields.VAR, FieldKind.VARIABLE, "count"),
                    Part.Label("to"),
                    Part.Slot(Slots.VALUE, SlotType.ANY, "0"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.VAR_CHANGE, Category.VARIABLES, Shape.STACK,
                listOf(
                    Part.Label("change"),
                    Part.Field(Fields.VAR, FieldKind.VARIABLE, "count"),
                    Part.Label("by"),
                    Part.Slot(Slots.VALUE, SlotType.NUMBER, "1"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.VAR_GET, Category.VARIABLES, Shape.VALUE,
                listOf(Part.Field(Fields.VAR, FieldKind.VARIABLE, "count")),
            ),
        )

        // ----------------------------------------------------------------- lists
        add(
            BlockSpec(
                BlockTypes.LIST_ADD, Category.LISTS, Shape.STACK,
                listOf(
                    Part.Label("add"),
                    Part.Slot(Slots.ITEM, SlotType.ANY, "thing"),
                    Part.Label("to"),
                    Part.Field(Fields.LIST, FieldKind.LIST_NAME, "items"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.LIST_SET, Category.LISTS, Shape.STACK,
                listOf(
                    Part.Label("set item"),
                    Part.Slot(Slots.INDEX, SlotType.NUMBER, "1"),
                    Part.Label("of"),
                    Part.Field(Fields.LIST, FieldKind.LIST_NAME, "items"),
                    Part.Label("to"),
                    Part.Slot(Slots.VALUE, SlotType.ANY, "thing"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.LIST_REMOVE, Category.LISTS, Shape.STACK,
                listOf(
                    Part.Label("remove item"),
                    Part.Slot(Slots.INDEX, SlotType.NUMBER, "1"),
                    Part.Label("of"),
                    Part.Field(Fields.LIST, FieldKind.LIST_NAME, "items"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.LIST_CLEAR, Category.LISTS, Shape.STACK,
                listOf(Part.Label("clear"), Part.Field(Fields.LIST, FieldKind.LIST_NAME, "items")),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.LIST_GET, Category.LISTS, Shape.VALUE,
                listOf(
                    Part.Label("item"),
                    Part.Slot(Slots.INDEX, SlotType.NUMBER, "1"),
                    Part.Label("of"),
                    Part.Field(Fields.LIST, FieldKind.LIST_NAME, "items"),
                ),
                help = "Lists are 1-based, like Scratch. Item 1 is the first one.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.LIST_LENGTH, Category.LISTS, Shape.VALUE,
                listOf(Part.Label("length of"), Part.Field(Fields.LIST, FieldKind.LIST_NAME, "items")),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.LIST_INDEX_OF, Category.LISTS, Shape.VALUE,
                listOf(
                    Part.Label("index of"),
                    Part.Slot(Slots.ITEM, SlotType.ANY, "thing"),
                    Part.Label("in"),
                    Part.Field(Fields.LIST, FieldKind.LIST_NAME, "items"),
                ),
                help = "Gives 0 when the item is not in the list.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.LIST_CONTAINS, Category.LISTS, Shape.BOOLEAN,
                listOf(
                    Part.Field(Fields.LIST, FieldKind.LIST_NAME, "items"),
                    Part.Label("contains"),
                    Part.Slot(Slots.ITEM, SlotType.ANY, "thing"),
                ),
            ),
        )

        // ------------------------------------------------------------------ math
        add(
            BlockSpec(
                BlockTypes.NUMBER, Category.MATH, Shape.VALUE,
                listOf(Part.Field(Fields.VALUE, FieldKind.NUMBER, "0")),
            ),
        )
        addAll(
            listOf(
                BlockTypes.ADD to "+",
                BlockTypes.SUB to "−",
                BlockTypes.MUL to "×",
                BlockTypes.DIV to "÷",
                BlockTypes.MOD to "mod",
            ).map { (type, symbol) ->
                BlockSpec(
                    type, Category.MATH, Shape.VALUE,
                    listOf(
                        Part.Slot(Slots.A, SlotType.NUMBER, "1"),
                        Part.Label(symbol),
                        Part.Slot(Slots.B, SlotType.NUMBER, "1"),
                    ),
                )
            },
        )
        add(
            BlockSpec(
                BlockTypes.POW, Category.MATH, Shape.VALUE,
                listOf(
                    Part.Slot(Slots.A, SlotType.NUMBER, "2"),
                    Part.Label("to the power of"),
                    Part.Slot(Slots.B, SlotType.NUMBER, "3"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.MATH_FN, Category.MATH, Shape.VALUE,
                listOf(
                    Part.Field(Fields.FUNC, FieldKind.CHOICE, "sqrt", MATH_FUNCTIONS),
                    Part.Label("of"),
                    Part.Slot(Slots.A, SlotType.NUMBER, "9"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.MIN_MAX, Category.MATH, Shape.VALUE,
                listOf(
                    Part.Field(Fields.CHOICE, FieldKind.CHOICE, "min", listOf("min", "max")),
                    Part.Label("of"),
                    Part.Slot(Slots.A, SlotType.NUMBER, "1"),
                    Part.Label("and"),
                    Part.Slot(Slots.B, SlotType.NUMBER, "2"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.RANDOM, Category.MATH, Shape.VALUE,
                listOf(
                    Part.Label("random"),
                    Part.Slot(Slots.FROM, SlotType.NUMBER, "1"),
                    Part.Label("to"),
                    Part.Slot(Slots.TO, SlotType.NUMBER, "10"),
                ),
                help = "A whole number, both ends included.",
            ),
        )

        // ----------------------------------------------------------------- logic
        add(
            BlockSpec(
                BlockTypes.COMPARE, Category.LOGIC, Shape.BOOLEAN,
                listOf(
                    Part.Slot(Slots.A, SlotType.ANY, "1"),
                    Part.Field(Fields.OP, FieldKind.CHOICE, "=", COMPARE_OPS),
                    Part.Slot(Slots.B, SlotType.ANY, "1"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.AND, Category.LOGIC, Shape.BOOLEAN,
                listOf(
                    Part.Slot(Slots.A, SlotType.BOOLEAN, editable = false),
                    Part.Label("and"),
                    Part.Slot(Slots.B, SlotType.BOOLEAN, editable = false),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.OR, Category.LOGIC, Shape.BOOLEAN,
                listOf(
                    Part.Slot(Slots.A, SlotType.BOOLEAN, editable = false),
                    Part.Label("or"),
                    Part.Slot(Slots.B, SlotType.BOOLEAN, editable = false),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.NOT, Category.LOGIC, Shape.BOOLEAN,
                listOf(Part.Label("not"), Part.Slot(Slots.A, SlotType.BOOLEAN, editable = false)),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.BOOL, Category.LOGIC, Shape.BOOLEAN,
                listOf(Part.Field(Fields.VALUE, FieldKind.CHOICE, "true", listOf("true", "false"))),
            ),
        )

        // ------------------------------------------------------------------ text
        add(
            BlockSpec(
                BlockTypes.TEXT, Category.TEXT, Shape.VALUE,
                listOf(Part.Field(Fields.VALUE, FieldKind.TEXT, "hello")),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.TEXT_JOIN, Category.TEXT, Shape.VALUE,
                listOf(
                    Part.Label("join"),
                    Part.Slot(Slots.A, SlotType.ANY, "hello "),
                    Part.Slot(Slots.B, SlotType.ANY, "world"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.TEXT_LENGTH, Category.TEXT, Shape.VALUE,
                listOf(Part.Label("length of"), Part.Slot(Slots.TEXT, SlotType.TEXT, "hello")),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.TEXT_CHAR_AT, Category.TEXT, Shape.VALUE,
                listOf(
                    Part.Label("letter"),
                    Part.Slot(Slots.INDEX, SlotType.NUMBER, "1"),
                    Part.Label("of"),
                    Part.Slot(Slots.TEXT, SlotType.TEXT, "hello"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.TEXT_SUB, Category.TEXT, Shape.VALUE,
                listOf(
                    Part.Label("part of"),
                    Part.Slot(Slots.TEXT, SlotType.TEXT, "hello"),
                    Part.Label("from"),
                    Part.Slot(Slots.FROM, SlotType.NUMBER, "1"),
                    Part.Label("to"),
                    Part.Slot(Slots.TO, SlotType.NUMBER, "3"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.TEXT_CASE, Category.TEXT, Shape.VALUE,
                listOf(
                    Part.Field(Fields.CHOICE, FieldKind.CHOICE, "UPPERCASE", TEXT_CASES),
                    Part.Slot(Slots.TEXT, SlotType.TEXT, "hello"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.TEXT_CONTAINS, Category.TEXT, Shape.BOOLEAN,
                listOf(
                    Part.Slot(Slots.TEXT, SlotType.TEXT, "hello world"),
                    Part.Label("contains"),
                    Part.Slot(Slots.B, SlotType.TEXT, "world"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.TEXT_SPLIT, Category.TEXT, Shape.VALUE,
                listOf(
                    Part.Label("split"),
                    Part.Slot(Slots.TEXT, SlotType.TEXT, "a,b,c"),
                    Part.Label("by"),
                    Part.Slot(Slots.SEP, SlotType.TEXT, ","),
                ),
                help = "Produces a list.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.TO_NUMBER, Category.TEXT, Shape.VALUE,
                listOf(Part.Slot(Slots.TEXT, SlotType.ANY, "42"), Part.Label("as number")),
            ),
        )

        // ------------------------------------------------------------- functions
        add(
            BlockSpec(
                BlockTypes.FUN_DEF, Category.FUNCTIONS, Shape.HAT,
                listOf(
                    Part.Label("fun"),
                    Part.Field(Fields.NAME, FieldKind.TEXT, "greet"),
                    Part.Label("("),
                    Part.Field(Fields.PARAMS, FieldKind.TEXT, "who"),
                    Part.Label(")"),
                ),
                help = "Names a group of blocks. Parameters are comma separated.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.CALL, Category.FUNCTIONS, Shape.STACK,
                parts = listOf(
                    Part.Label("call"),
                    Part.Field(Fields.NAME, FieldKind.FUNCTION_NAME, "greet"),
                ),
                help = "Runs one of your functions.",
                dynamicParts = { block, ws -> callParts(block, ws, prefix = "call") },
            ),
        )
        add(
            BlockSpec(
                BlockTypes.CALL_VALUE, Category.FUNCTIONS, Shape.VALUE,
                parts = listOf(
                    Part.Label("result of"),
                    Part.Field(Fields.NAME, FieldKind.FUNCTION_NAME, "greet"),
                ),
                help = "Runs one of your functions and uses whatever it returns.",
                dynamicParts = { block, ws -> callParts(block, ws, prefix = "result of") },
            ),
        )
        add(
            BlockSpec(
                BlockTypes.RETURN, Category.FUNCTIONS, Shape.CAP,
                listOf(Part.Label("return"), Part.Slot(Slots.VALUE, SlotType.ANY, "0")),
            ),
        )

        // ------------------------------------------------------------ web (client)
        add(
            BlockSpec(
                BlockTypes.WEB_GET, Category.WEB, Shape.VALUE,
                listOf(
                    Part.Label("get text from"),
                    Part.Slot(Slots.URL, SlotType.TEXT, "https://example.com"),
                ),
                help = "Fetches a page or an API and gives back whatever it said.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.WEB_POST, Category.WEB, Shape.VALUE,
                listOf(
                    Part.Label("post"),
                    Part.Slot(Slots.BODY, SlotType.TEXT, "hello"),
                    Part.Label("to"),
                    Part.Slot(Slots.URL, SlotType.TEXT, "https://example.com"),
                ),
                help = "Sends some text to a web address and gives back the reply.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.WEB_STATUS, Category.WEB, Shape.VALUE,
                listOf(
                    Part.Label("status code from"),
                    Part.Slot(Slots.URL, SlotType.TEXT, "https://example.com"),
                ),
                help = "200 means it worked, 404 means it was not there.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.JSON_FIELD, Category.WEB, Shape.VALUE,
                listOf(
                    Part.Label("field"),
                    Part.Slot(Slots.PATH, SlotType.TEXT, "name"),
                    Part.Label("of JSON"),
                    Part.Slot(Slots.TEXT, SlotType.TEXT, "{}"),
                ),
                help = "Digs a value out of JSON text. Use dots for nesting and numbers for " +
                    "list positions, like \"results.0.name\".",
            ),
        )

        // ------------------------------------------------------------ web (server)
        add(
            BlockSpec(
                BlockTypes.SERVER_START, Category.SERVER, Shape.STACK,
                listOf(
                    Part.Label("web server on port"),
                    Part.Slot(Slots.PORT, SlotType.NUMBER, "8080"),
                    Part.Body(Bodies.ROUTES),
                ),
                help = "Starts a web server and keeps it running until you press Stop. Put " +
                    "route blocks inside.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.SERVER_ROUTE, Category.SERVER, Shape.STACK,
                listOf(
                    Part.Label("on"),
                    Part.Field(Fields.METHOD, FieldKind.CHOICE, "GET", HTTP_METHODS),
                    Part.Slot(Slots.PATH, SlotType.TEXT, "/hello"),
                    Part.Body(Bodies.DO),
                ),
                help = "Runs the blocks inside whenever someone visits this address.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.SERVER_RESPOND, Category.SERVER, Shape.STACK,
                listOf(Part.Label("respond with"), Part.Slot(Slots.TEXT, SlotType.ANY, "Hello!")),
                help = "What the visitor sees.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.SERVER_RESPOND_STATUS, Category.SERVER, Shape.STACK,
                listOf(
                    Part.Label("respond"),
                    Part.Slot(Slots.STATUS, SlotType.NUMBER, "404"),
                    Part.Label("with"),
                    Part.Slot(Slots.TEXT, SlotType.ANY, "Not found"),
                ),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.REQUEST_PATH, Category.SERVER, Shape.VALUE,
                listOf(Part.Label("request path")),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.REQUEST_QUERY, Category.SERVER, Shape.VALUE,
                listOf(
                    Part.Label("query"),
                    Part.Slot(Slots.NAME, SlotType.TEXT, "name"),
                ),
                help = "For /hello?name=Ada, query \"name\" is \"Ada\".",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.REQUEST_BODY, Category.SERVER, Shape.VALUE,
                listOf(Part.Label("request body")),
            ),
        )

        // ----------------------------------------------------------------- screen
        add(
            BlockSpec(
                BlockTypes.UI_SCREEN, Category.SCREEN, Shape.STACK,
                listOf(Part.Label("show screen"), Part.Body(Bodies.DO)),
                help = "Puts a screen on show and keeps it there until you press Stop. The " +
                    "blocks inside run again every time anything changes, which is exactly how " +
                    "Compose works.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.UI_COLUMN, Category.SCREEN, Shape.STACK,
                listOf(Part.Label("column"), Part.Body(Bodies.DO)),
                help = "Stacks what is inside it from top to bottom.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.UI_ROW, Category.SCREEN, Shape.STACK,
                listOf(Part.Label("row"), Part.Body(Bodies.DO)),
                help = "Lines up what is inside it from left to right.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.UI_HEADING, Category.SCREEN, Shape.STACK,
                listOf(Part.Label("heading"), Part.Slot(Slots.MESSAGE, SlotType.ANY, "My app")),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.UI_TEXT, Category.SCREEN, Shape.STACK,
                listOf(Part.Label("text"), Part.Slot(Slots.MESSAGE, SlotType.ANY, "Hello!")),
            ),
        )
        add(
            BlockSpec(
                BlockTypes.UI_BUTTON, Category.SCREEN, Shape.STACK,
                listOf(
                    Part.Label("button"),
                    Part.Slot(Slots.LABEL, SlotType.TEXT, "Tap me"),
                    Part.Body(Bodies.DO),
                ),
                help = "Runs the blocks inside whenever someone presses it.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.UI_INPUT, Category.SCREEN, Shape.STACK,
                listOf(
                    Part.Label("input"),
                    Part.Slot(Slots.LABEL, SlotType.TEXT, "Your name"),
                    Part.Label("into"),
                    Part.Field(Fields.VAR, FieldKind.VARIABLE, "count"),
                ),
                help = "A box to type in. Whatever is typed goes straight into the variable.",
            ),
        )
        add(
            BlockSpec(
                BlockTypes.UI_SPACE, Category.SCREEN, Shape.STACK,
                listOf(Part.Label("space")),
            ),
        )
    }

    val byType: Map<String, BlockSpec> = specs.associateBy { it.type }

    fun spec(type: String): BlockSpec =
        byType[type] ?: error("Unknown block type '$type'")

    fun specOrNull(type: String): BlockSpec? = byType[type]

    /** Palette contents, in the order the categories are declared. */
    val byCategory: Map<Category, List<BlockSpec>> =
        Category.entries.associateWith { cat -> specs.filter { it.category == cat } }

    /** Slot name for the n-th argument of a `call` block. */
    fun argSlot(index: Int): String = "arg$index"

    private fun callParts(block: Block, workspace: Workspace, prefix: String): List<Part> {
        val name = block.field(Fields.NAME)
        val params = workspace.functionParams(name)
        return buildList {
            add(Part.Label(prefix))
            add(Part.Field(Fields.NAME, FieldKind.FUNCTION_NAME, name))
            params.forEachIndexed { index, param ->
                add(Part.Label("$param:"))
                add(Part.Slot(argSlot(index), SlotType.ANY, ""))
            }
        }
    }
}
