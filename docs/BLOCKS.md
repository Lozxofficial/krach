# Block reference

Every block Krach Blocks knows about, generated from the catalog by `DumpSamples.writeBlockReference`.

Shapes:

| Shape | Means |
| --- | --- |
| hat | Starts a script. Nothing can go above it. |
| stack | An ordinary instruction. Blocks snap above and below. |
| cap | Ends a sequence - nothing can follow it. |
| value | A rounded reporter. Drop it into a slot to use what it produces. |
| condition | A hexagon. Only fits the hexagonal slots of `if`, `while` and friends. |

## Events

| Block | Shape | Notes |
| --- | --- | --- |
| `when program starts` | hat | Everything under this block runs when you press Run. |

## Control

| Block | Shape | Notes |
| --- | --- | --- |
| `repeat (10) times { do }` | stack | Runs the blocks inside a fixed number of times. |
| `repeat while (cond) { do }` | stack | Keeps running the blocks inside for as long as the condition is true. |
| `for [count] from (1) to (10) { do }` | stack | Counts a variable up from one number to another. |
| `for each [count] in list [items] { do }` | stack | Runs the blocks inside once for every item in a list. |
| `if (cond) then { then }` | stack | Runs the blocks inside only when the condition is true. |
| `if (cond) then { then } else { else }` | stack | Picks one of two groups of blocks. |
| `wait (1) seconds` | stack | Pauses before running the next block. |
| `break out of loop` | cap |  |
| `next loop turn` | cap |  |
| `stop program` | cap |  |

## Output

| Block | Shape | Notes |
| --- | --- | --- |
| `println (Hello!)` | stack | Writes a line to the console. |
| `print (Hello)` | stack | Writes to the console without starting a new line. |
| `clear console` | stack |  |
| `ask (What is your name?) and wait` | stack | Asks the person running the program a question. The reply lands in `answer`. |
| `answer` | value |  |

## Logic

| Block | Shape | Notes |
| --- | --- | --- |
| `(1) [=] (1)` | condition |  |
| `(a) and (b)` | condition |  |
| `(a) or (b)` | condition |  |
| `not (a)` | condition |  |
| `[true]` | condition |  |

## Math

| Block | Shape | Notes |
| --- | --- | --- |
| `[0]` | value |  |
| `(1) + (1)` | value |  |
| `(1) − (1)` | value |  |
| `(1) × (1)` | value |  |
| `(1) ÷ (1)` | value |  |
| `(1) mod (1)` | value |  |
| `(2) to the power of (3)` | value |  |
| `[sqrt] of (9)` | value |  |
| `[min] of (1) and (2)` | value |  |
| `random (1) to (10)` | value | A whole number, both ends included. |

## Text

| Block | Shape | Notes |
| --- | --- | --- |
| `[hello]` | value |  |
| `join (hello ) (world)` | value |  |
| `length of (hello)` | value |  |
| `letter (1) of (hello)` | value |  |
| `part of (hello) from (1) to (3)` | value |  |
| `[UPPERCASE] (hello)` | value |  |
| `(hello world) contains (world)` | condition |  |
| `split (a,b,c) by (,)` | value | Produces a list. |
| `(42) as number` | value |  |

## Variables

| Block | Shape | Notes |
| --- | --- | --- |
| `set [count] to (0)` | stack |  |
| `change [count] by (1)` | stack |  |
| `[count]` | value |  |

## Lists

| Block | Shape | Notes |
| --- | --- | --- |
| `add (thing) to [items]` | stack |  |
| `set item (1) of [items] to (thing)` | stack |  |
| `remove item (1) of [items]` | stack |  |
| `clear [items]` | stack |  |
| `item (1) of [items]` | value | Lists are 1-based, like Scratch. Item 1 is the first one. |
| `length of [items]` | value |  |
| `index of (thing) in [items]` | value | Gives 0 when the item is not in the list. |
| `[items] contains (thing)` | condition |  |

## Functions

| Block | Shape | Notes |
| --- | --- | --- |
| `fun [greet] ( [who] )` | hat | Names a group of blocks. Parameters are comma separated. |
| `call [greet]` | stack | Runs one of your functions. |
| `result of [greet]` | value | Runs one of your functions and uses whatever it returns. |
| `return (0)` | cap |  |

## Web

| Block | Shape | Notes |
| --- | --- | --- |
| `get text from (https://example.com)` | value | Fetches a page or an API and gives back whatever it said. |
| `post (hello) to (https://example.com)` | value | Sends some text to a web address and gives back the reply. |
| `status code from (https://example.com)` | value | 200 means it worked, 404 means it was not there. |
| `field (name) of JSON ({})` | value | Digs a value out of JSON text. Use dots for nesting and numbers for list positions, like "results.0.name". |

## Server

| Block | Shape | Notes |
| --- | --- | --- |
| `web server on port (8080) { routes }` | stack | Starts a web server and keeps it running until you press Stop. Put route blocks inside. |
| `on [GET] (/hello) { do }` | stack | Runs the blocks inside whenever someone visits this address. |
| `respond with (Hello!)` | stack | What the visitor sees. |
| `respond (404) with (Not found)` | stack |  |
| `request path` | value |  |
| `query (name)` | value | For /hello?name=Ada, query "name" is "Ada". |
| `request body` | value |  |

## Screen

| Block | Shape | Notes |
| --- | --- | --- |
| `show screen { do }` | stack | Puts a screen on show and keeps it there until you press Stop. The blocks inside run again every time anything changes, which is exactly how Compose works. |
| `column { do }` | stack | Stacks what is inside it from top to bottom. |
| `row { do }` | stack | Lines up what is inside it from left to right. |
| `heading (My app)` | stack |  |
| `text (Hello!)` | stack |  |
| `button (Tap me) { do }` | stack | Runs the blocks inside whenever someone presses it. |
| `input (Your name) into [count]` | stack | A box to type in. Whatever is typed goes straight into the variable. |
| `space` | stack |  |

## How values behave

- Numbers are doubles, and print without a trailing `.0`: `4`, not `4.0`.
- Lists are 1-based. Item 1 is the first one.
- Anything converts to anything: text that looks like a number compares as a
  number, and a number dropped into a text slot prints as text.
- Reading an item past the end of a list gives empty text rather than an error.
- `stop program` ends everything; `return` ends the function it is in.
