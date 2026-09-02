package dev.krach.blocks.project

import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockTypes
import dev.krach.blocks.model.Bodies
import dev.krach.blocks.model.Fields
import dev.krach.blocks.model.Script
import dev.krach.blocks.model.Slots
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.model.newBlockId

/** Programs that ship with the app, so there is always something to press Run on. */
object Samples {

    fun all(): List<Workspace> = listOf(
        helloBlocks(),
        fizzBuzz(),
        shoppingList(),
        guessTheNumber(),
        functions(),
        webRequest(),
        webServer(),
        counterApp(),
    )

    fun named(name: String): Workspace? = all().firstOrNull { it.name == name }

    fun default(): Workspace = helloBlocks()

    // ------------------------------------------------------------------- programs

    fun helloBlocks(): Workspace = Workspace(
        name = "Hello, blocks",
        variables = listOf("count"),
        lists = listOf("items"),
        scripts = listOf(
            script(
                40.0, 40.0,
                b(BlockTypes.ON_START),
                b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "Hello from Krach Blocks!"),
                b(BlockTypes.FOR_RANGE, Fields.VAR to "count")
                    .lit(Slots.FROM, "1")
                    .lit(Slots.TO, "5")
                    .body(
                        Bodies.DO,
                        b(BlockTypes.PRINTLN).slot(
                            Slots.MESSAGE,
                            join(text("count is "), variable("count")),
                        ),
                    ),
                b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "That is all."),
            ),
        ),
    )

    fun fizzBuzz(): Workspace = Workspace(
        name = "FizzBuzz",
        variables = listOf("count"),
        lists = listOf("items"),
        scripts = listOf(
            script(
                40.0, 40.0,
                b(BlockTypes.ON_START),
                b(BlockTypes.FOR_RANGE, Fields.VAR to "count")
                    .lit(Slots.FROM, "1")
                    .lit(Slots.TO, "20")
                    .body(
                        Bodies.DO,
                        divisibleBy(
                            15,
                            then = b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "FizzBuzz"),
                            otherwise = divisibleBy(
                                3,
                                then = b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "Fizz"),
                                otherwise = divisibleBy(
                                    5,
                                    then = b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "Buzz"),
                                    otherwise = b(BlockTypes.PRINTLN).slot(Slots.MESSAGE, variable("count")),
                                ),
                            ),
                        ),
                    ),
            ),
        ),
    )

    fun shoppingList(): Workspace = Workspace(
        name = "Shopping list",
        variables = listOf("thing"),
        lists = listOf("shopping"),
        scripts = listOf(
            script(
                40.0, 40.0,
                b(BlockTypes.ON_START),
                b(BlockTypes.LIST_CLEAR, Fields.LIST to "shopping"),
                b(BlockTypes.LIST_ADD, Fields.LIST to "shopping").lit(Slots.ITEM, "apples"),
                b(BlockTypes.LIST_ADD, Fields.LIST to "shopping").lit(Slots.ITEM, "bread"),
                b(BlockTypes.LIST_ADD, Fields.LIST to "shopping").lit(Slots.ITEM, "coffee"),
                b(BlockTypes.PRINTLN).slot(
                    Slots.MESSAGE,
                    join(
                        text("You need "),
                        join(b(BlockTypes.LIST_LENGTH, Fields.LIST to "shopping"), text(" things:")),
                    ),
                ),
                b(BlockTypes.FOR_EACH, Fields.VAR to "thing", Fields.LIST to "shopping")
                    .body(
                        Bodies.DO,
                        b(BlockTypes.PRINTLN).slot(Slots.MESSAGE, join(text(" - "), variable("thing"))),
                    ),
                b(BlockTypes.IF)
                    .slot(
                        Slots.COND,
                        b(BlockTypes.LIST_CONTAINS, Fields.LIST to "shopping").lit(Slots.ITEM, "coffee"),
                    )
                    .body(
                        Bodies.THEN,
                        b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "Do not forget the coffee."),
                    ),
            ),
        ),
    )

    fun guessTheNumber(): Workspace = Workspace(
        name = "Guess the number",
        variables = listOf("secret", "guess", "tries"),
        lists = listOf("items"),
        scripts = listOf(
            script(
                40.0, 40.0,
                b(BlockTypes.ON_START),
                b(BlockTypes.VAR_SET, Fields.VAR to "secret")
                    .slot(Slots.VALUE, b(BlockTypes.RANDOM).lit(Slots.FROM, "1").lit(Slots.TO, "100")),
                b(BlockTypes.VAR_SET, Fields.VAR to "guess").lit(Slots.VALUE, "0"),
                b(BlockTypes.VAR_SET, Fields.VAR to "tries").lit(Slots.VALUE, "0"),
                b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "I am thinking of a number between 1 and 100."),
                b(BlockTypes.WHILE)
                    .slot(
                        Slots.COND,
                        b(BlockTypes.COMPARE, Fields.OP to "≠")
                            .slot(Slots.A, variable("guess"))
                            .slot(Slots.B, variable("secret")),
                    )
                    .body(
                        Bodies.DO,
                        b(BlockTypes.ASK).lit(Slots.PROMPT, "Your guess?"),
                        b(BlockTypes.VAR_SET, Fields.VAR to "guess")
                            .slot(Slots.VALUE, b(BlockTypes.TO_NUMBER).slot(Slots.TEXT, b(BlockTypes.ANSWER))),
                        b(BlockTypes.VAR_CHANGE, Fields.VAR to "tries").lit(Slots.VALUE, "1"),
                        b(BlockTypes.IF_ELSE)
                            .slot(
                                Slots.COND,
                                b(BlockTypes.COMPARE, Fields.OP to "<")
                                    .slot(Slots.A, variable("guess"))
                                    .slot(Slots.B, variable("secret")),
                            )
                            .body(Bodies.THEN, b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "Higher!"))
                            .body(
                                Bodies.ELSE,
                                b(BlockTypes.IF)
                                    .slot(
                                        Slots.COND,
                                        b(BlockTypes.COMPARE, Fields.OP to ">")
                                            .slot(Slots.A, variable("guess"))
                                            .slot(Slots.B, variable("secret")),
                                    )
                                    .body(Bodies.THEN, b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "Lower!")),
                            ),
                    ),
                b(BlockTypes.PRINTLN).slot(
                    Slots.MESSAGE,
                    join(text("Got it in "), join(variable("tries"), text(" tries!"))),
                ),
            ),
        ),
    )

    fun functions(): Workspace = Workspace(
        name = "Functions",
        variables = listOf("count"),
        lists = listOf("items"),
        scripts = listOf(
            script(
                40.0, 40.0,
                b(BlockTypes.FUN_DEF, Fields.NAME to "greet", Fields.PARAMS to "who"),
                b(BlockTypes.PRINTLN).slot(
                    Slots.MESSAGE,
                    join(text("Hello, "), join(variable("who"), text("!"))),
                ),
            ),
            script(
                40.0, 200.0,
                b(BlockTypes.FUN_DEF, Fields.NAME to "square", Fields.PARAMS to "n"),
                b(BlockTypes.RETURN).slot(
                    Slots.VALUE,
                    b(BlockTypes.MUL).slot(Slots.A, variable("n")).slot(Slots.B, variable("n")),
                ),
            ),
            script(
                420.0, 40.0,
                b(BlockTypes.ON_START),
                b(BlockTypes.CALL, Fields.NAME to "greet").lit("arg0", "world"),
                b(BlockTypes.FOR_RANGE, Fields.VAR to "count")
                    .lit(Slots.FROM, "1")
                    .lit(Slots.TO, "5")
                    .body(
                        Bodies.DO,
                        b(BlockTypes.PRINTLN).slot(
                            Slots.MESSAGE,
                            join(
                                join(variable("count"), text(" squared is ")),
                                b(BlockTypes.CALL_VALUE, Fields.NAME to "square").slot("arg0", variable("count")),
                            ),
                        ),
                    ),
            ),
        ),
    )

    fun webRequest(): Workspace = Workspace(
        name = "Web request",
        variables = listOf("reply"),
        lists = listOf("items"),
        scripts = listOf(
            script(
                40.0, 40.0,
                b(BlockTypes.ON_START),
                b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "Asking GitHub about Kotlin..."),
                b(BlockTypes.VAR_SET, Fields.VAR to "reply").slot(
                    Slots.VALUE,
                    b(BlockTypes.WEB_GET)
                        .lit(Slots.URL, "https://api.github.com/repos/JetBrains/kotlin"),
                ),
                b(BlockTypes.PRINTLN).slot(
                    Slots.MESSAGE,
                    join(
                        text("Kotlin has "),
                        join(
                            b(BlockTypes.JSON_FIELD)
                                .lit(Slots.PATH, "stargazers_count")
                                .slot(Slots.TEXT, variable("reply")),
                            text(" stars on GitHub."),
                        ),
                    ),
                ),
            ),
        ),
    )

    fun webServer(): Workspace = Workspace(
        name = "Web server",
        variables = listOf("visits"),
        lists = listOf("items"),
        scripts = listOf(
            script(
                40.0, 40.0,
                b(BlockTypes.ON_START),
                b(BlockTypes.VAR_SET, Fields.VAR to "visits").lit(Slots.VALUE, "0"),
                b(BlockTypes.SERVER_START).lit(Slots.PORT, "8080").body(
                    Bodies.ROUTES,
                    b(BlockTypes.SERVER_ROUTE, Fields.METHOD to "GET")
                        .lit(Slots.PATH, "/")
                        .body(
                            Bodies.DO,
                            b(BlockTypes.SERVER_RESPOND)
                                .lit(Slots.TEXT, "Hello! Try /greet?name=Ada or /count"),
                        ),
                    b(BlockTypes.SERVER_ROUTE, Fields.METHOD to "GET")
                        .lit(Slots.PATH, "/greet")
                        .body(
                            Bodies.DO,
                            b(BlockTypes.VAR_CHANGE, Fields.VAR to "visits").lit(Slots.VALUE, "1"),
                            b(BlockTypes.SERVER_RESPOND).slot(
                                Slots.TEXT,
                                join(
                                    text("Hello, "),
                                    join(
                                        b(BlockTypes.REQUEST_QUERY).lit(Slots.NAME, "name"),
                                        text("!"),
                                    ),
                                ),
                            ),
                        ),
                    b(BlockTypes.SERVER_ROUTE, Fields.METHOD to "GET")
                        .lit(Slots.PATH, "/count")
                        .body(
                            Bodies.DO,
                            b(BlockTypes.SERVER_RESPOND).slot(
                                Slots.TEXT,
                                join(text("Greetings so far: "), variable("visits")),
                            ),
                        ),
                ),
            ),
        ),
    )

    fun counterApp(): Workspace = Workspace(
        name = "Counter app",
        variables = listOf("count", "name"),
        lists = listOf("items"),
        scripts = listOf(
            script(
                40.0, 40.0,
                b(BlockTypes.ON_START),
                b(BlockTypes.VAR_SET, Fields.VAR to "count").lit(Slots.VALUE, "0"),
                b(BlockTypes.VAR_SET, Fields.VAR to "name").lit(Slots.VALUE, "world"),
                b(BlockTypes.UI_SCREEN).body(
                    Bodies.DO,
                    b(BlockTypes.UI_HEADING).lit(Slots.MESSAGE, "Counter"),
                    b(BlockTypes.UI_TEXT).slot(
                        Slots.MESSAGE,
                        join(text("Count: "), variable("count")),
                    ),
                    b(BlockTypes.UI_ROW).body(
                        Bodies.DO,
                        b(BlockTypes.UI_BUTTON).lit(Slots.LABEL, "Add one").body(
                            Bodies.DO,
                            b(BlockTypes.VAR_CHANGE, Fields.VAR to "count").lit(Slots.VALUE, "1"),
                        ),
                        b(BlockTypes.UI_BUTTON).lit(Slots.LABEL, "Reset").body(
                            Bodies.DO,
                            b(BlockTypes.VAR_SET, Fields.VAR to "count").lit(Slots.VALUE, "0"),
                        ),
                    ),
                    b(BlockTypes.UI_SPACE),
                    b(BlockTypes.UI_INPUT, Fields.VAR to "name").lit(Slots.LABEL, "Your name"),
                    b(BlockTypes.UI_TEXT).slot(
                        Slots.MESSAGE,
                        join(text("Hello, "), join(variable("name"), text("!"))),
                    ),
                ),
            ),
        ),
    )

    // -------------------------------------------------------------------- builders

    private fun divisibleBy(divisor: Int, then: Block, otherwise: Block): Block =
        b(BlockTypes.IF_ELSE)
            .slot(
                Slots.COND,
                b(BlockTypes.COMPARE, Fields.OP to "=")
                    .slot(
                        Slots.A,
                        b(BlockTypes.MOD).slot(Slots.A, variable("count")).lit(Slots.B, divisor.toString()),
                    )
                    .lit(Slots.B, "0"),
            )
            .body(Bodies.THEN, then)
            .body(Bodies.ELSE, otherwise)

    private fun b(type: String, vararg fields: Pair<String, String>): Block =
        Block(id = newBlockId(), type = type, fields = fields.toMap())

    private fun text(value: String): Block = b(BlockTypes.TEXT, Fields.VALUE to value)

    private fun variable(name: String): Block = b(BlockTypes.VAR_GET, Fields.VAR to name)

    private fun join(left: Block, right: Block): Block =
        b(BlockTypes.TEXT_JOIN).slot(Slots.A, left).slot(Slots.B, right)

    private fun Block.slot(name: String, child: Block): Block = withInput(name, child)

    private fun Block.lit(name: String, value: String): Block = withField(name, value)

    private fun Block.body(name: String, vararg blocks: Block): Block = withBody(name, blocks.toList())

    private fun script(x: Double, y: Double, vararg blocks: Block): Script =
        Script(newBlockId("s"), x, y, blocks.toList())
}
