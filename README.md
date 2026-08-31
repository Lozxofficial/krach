# Krach Blocks

Block coding for Kotlin, on Android, Windows, macOS and Arch Linux.

Snap blocks together to build a program, press **Run** to watch it work, and open the **Kotlin** pane
to read the real Kotlin your blocks mean. The generated code is not a toy translation: it compiles
with `kotlinc` and behaves exactly like the program you just ran.

```
when program starts
  for count from 1 to 20
    if (count mod 15) = 0  then  println "FizzBuzz"
    else …
```

becomes

```kotlin
fun main() {
    for (i0 in 1..20) {
        count = i0.toDouble()
        if ((count % 15.0) == 0.0) {
            println("FizzBuzz")
        } else {
            …
        }
    }
}
```

## What is in the box

- **74 blocks** across twelve categories: events, control flow, output, logic, maths, text,
  variables, lists, your own functions, the web - both calling it and serving it - and screens.
  [docs/BLOCKS.md](docs/BLOCKS.md) lists every one.
- **A real editor.** Drag blocks from the palette or around the canvas, with snapping, drop
  indicators, nested C-blocks, expression slots that only accept expressions, and condition slots
  shaped so you can see what fits. Drag a block back to the palette to delete it.
- **An interpreter** that runs your program inside the app, highlights the block it is on, prints to
  a console, asks the user questions, and can be slowed down so you can watch it think.
- **A Kotlin code generator** that infers real types where it can (`var score: Double`, not
  `var score: Any?`) and emits `for (i in 1..20)` rather than a hand-rolled counter.
- **The web, both ways.** Blocks fetch pages and JSON APIs, and blocks *serve* HTTP: drop routes
  into a "web server on port" block and your program answers a browser. Both run on
  [Ktor](https://ktor.io), and the generated Kotlin is real Ktor client and `embeddedServer` code.
- **Screens made of blocks.** Drop a `show screen` block, fill it with headings, text, rows,
  buttons and input boxes, and press Run: the App tab draws it with real Compose, and the Kotlin
  pane shows the `Column`/`Button`/`OutlinedTextField` it means.
- **Eight example programs** to open from the menu: Hello blocks, FizzBuzz, Shopping list, Guess the
  number, Functions, Web request, Web server, and Counter app.

## Running it

You need a JDK 17 or newer. Everything else Gradle fetches on the first build.

```sh
./gradlew :desktopApp:run
```

That works the same on Windows, macOS and Linux.

### Installers

| Platform | Command | Result |
| --- | --- | --- |
| Windows | `gradlew.bat :desktopApp:packageReleaseMsi` | `desktopApp/build/compose/binaries/main-release/msi/*.msi` |
| macOS | `./gradlew :desktopApp:packageReleaseDmg` | `…/main-release/dmg/*.dmg` |
| Debian, Ubuntu | `./gradlew :desktopApp:packageReleaseDeb` | `…/main-release/deb/*.deb` |
| Arch, Manjaro, EndeavourOS | `cd packaging/arch && makepkg -si` | installs `krach-blocks` |
| Any Linux | `./gradlew :desktopApp:createReleaseDistributable` | a self-contained folder under `…/main-release/app/` |

Each installer must be built on the platform it targets, because it bundles that platform's Java
runtime — the installed app does not need a JDK. The `installers` GitHub Actions workflow builds all
four in one go; run it from the Actions tab or push a `v*` tag.

Arch is covered by a [PKGBUILD](packaging/arch/PKGBUILD) rather than by jpackage, which has no idea
about `pacman`. It installs an app image into `/opt/krach-blocks`, a launcher on `PATH`, and a
desktop entry.

### Updating and removing

| Platform | Update | Remove |
| --- | --- | --- |
| Windows | Run the newer `.msi`; it replaces the installed copy in place | Settings → Apps → Krach Blocks → Uninstall |
| macOS | Open the newer `.dmg` and drag the app over the old one | Drag Krach Blocks from Applications to the Trash |
| Debian, Ubuntu | `sudo apt install ./krach-blocks_1.2.0_amd64.deb` | `sudo apt remove krach-blocks` |
| Arch | `cd packaging/arch && makepkg -si` | `sudo pacman -R krach-blocks` |
| Android | Install the newer APK over the old one | Long-press the icon, then Uninstall |

**Every installer reads one version**, `krach.version` in `gradle.properties`. Raise it before
building anything you intend to hand to someone: a same-version `.msi` is not an upgrade as far as
Windows is concerned, and `dpkg` and `pacman` take the same view. For a one-off build, override it:

```sh
./gradlew :desktopApp:packageReleaseMsi -Pkrach.version=1.2.0
```

The `installers` workflow takes the version from the tag you push, so `git tag v1.2.0 && git push
--tags` produces installers that update cleanly over 1.0.0.

Two things that quietly break updates if you change them:

- **`upgradeUuid`** in `desktopApp/build.gradle.kts`. Windows matches installs by that id rather
  than by name, so changing it makes the next installer a *different product*: you get two copies of
  Krach Blocks installed side by side and neither can replace the other.
- **The Android signing key.** An APK only updates one signed with the same key. The debug key that
  `assembleRelease` uses is fine on your own device, but swapping in a real keystore later forces an
  uninstall and reinstall, which takes the saved projects with it.

Your saved projects live outside the app and survive both updating and removing - in
`%APPDATA%\krach-blocks` on Windows, `~/Library/Application Support/krach-blocks` on macOS, and
`~/.local/share/krach-blocks` on Linux. On Android they live in the app's own storage, so removing
the app removes them too.

### Android

Point the build at an Android SDK, then:

```sh
./gradlew :androidApp:installDebug     # onto a connected device or emulator
./gradlew :androidApp:assembleRelease  # an APK you can sideload
```

The SDK is found through `ANDROID_HOME`, `ANDROID_SDK_ROOT`, or `sdk.dir` in `local.properties`
(Android Studio writes that for you). **Without an SDK the Android modules are left out of the build
entirely**, so a desktop-only checkout still configures and builds cleanly — see
`settings.gradle.kts`.

`assembleRelease` signs with the debug key so the APK installs straight away. Swap in a real keystore
in `androidApp/build.gradle.kts` before publishing anywhere.

## How it is put together

```
core/       Kotlin only, no UI. The model, the layout engine, the interpreter,
            the code generator and the save format. Where the tests live.
ui/         Compose Multiplatform. Rendering, gestures, panels - and nothing else.
desktopApp/ Desktop window, file dialogs, jpackage configuration.
androidApp/ Activity and manifest.
```

The split is not decoration. Everything with an opinion lives in `core` and is tested headlessly;
`ui` only draws what `core` computes, so drawing, hit-testing and snapping cannot disagree.

Two ideas carry most of the weight:

**Deterministic layout.** `BlockLayouter` turns the block tree into rectangles from the model alone,
given text measurements. The renderer draws those rectangles, the pointer handler hit-tests them, and
the snapping logic measures distances between them. One source of truth, and it can be tested with a
fake that says every character is seven points wide.

**Immutable edits.** A block tree is immutable; every drag, retype and delete goes through a pure
function in `Edits`. Undo is a stack of previous workspaces, and the whole editing model can be
exercised without Compose.

## Tests

```sh
./gradlew :core:desktopTest    # engine tests, no display needed
./gradlew build                # everything, including the Compose modules
```

87 tests cover the interpreter, the editing operations, the layout engine, the web blocks and the
save format. `KtorWebAccessTest` is the honest one for networking: it starts a server *from blocks*
on a real port and fetches it *with blocks*, so nothing about the HTTP path is faked. The other
interesting one is `GeneratedKotlinTest`: it takes each sample program, generates Kotlin from it,
**compiles that Kotlin with the actual Kotlin compiler**, runs the result in a fresh JVM, and checks
the output matches what the in-app interpreter produced, line for line. A code generator that is only
checked against string assertions is a code generator that quietly emits nonsense.

`./gradlew :core:desktopTest` also writes the generated Kotlin for every sample into
`core/build/generated-samples/`, if you want to read it.

## The screen blocks

```
when program starts
  set count to 0
  show screen
    heading "Counter"
    text  join("Count: ", count)
    row
      button "Add one"  ->  change count by 1
      button "Reset"    ->  set count to 0
```

The blocks inside `show screen` are not run once and kept - they run **again** after every press
and every keystroke, so what is drawn always follows from the current variables. That is Compose's
central idea, arrived at from the other end, and it is the reason the generated code keeps those
variables in `mutableStateOf` and reaches them through a property: read one while drawing and
Compose knows to redraw when it changes.

`:core` has no Compose dependency. The interpreter builds a tree of plain data - `UiNode.Column`,
`UiNode.Button` and friends - and `:ui` draws it. That is what lets a screen be tested by
inspecting the tree it produced rather than by driving a user interface.

## The web blocks

```
when program starts
  web server on port (8080)
    on GET (/greet)
      respond with  join("Hello, ", join(query("name"), "!"))
```

Run that, open `http://localhost:8080/greet?name=Ada`, and your blocks answer the browser. The
Kotlin pane shows the `embeddedServer(ServerCIO, port = 8080) { routing { get("/greet") { ... } } }`
it means.

The right-hand pane has a **Web** tab beside Console and Kotlin, listing every request as it
happens - `→` for ones the program made, `←` for ones it answered - with status codes and a glimpse
of each reply. While a server is running that tab shows the address it is listening on, with a
button to open it (on desktop, where there is a browser to open).

Routes run one at a time, on the same coroutine as the rest of the program, so they share its
variables and a learner never meets a race condition. A route that fails returns 500 and the server
keeps going; `stop program` inside a route shuts the server down.

`:core` has no HTTP dependency at all - the interpreter talks to a `WebAccess` interface, which is
why the web blocks can be tested against a fake with no network in sight. `KtorWebAccess`, in the
JVM source set, is the real thing.

## Notes

- Programs run on the UI thread but yield constantly, so the editor stays responsive and **Stop**
  works immediately. A runaway loop is cut off after 20 million steps rather than freezing the app.
- Lists are 1-based, like Scratch, because the audience for a block editor is not usually thinking
  about zero-based indexing yet. The generated Kotlin does the conversion.
- Numbers are `Double` throughout, and print as `4` rather than `4.0`.
- The Android app declares `INTERNET`; a web server started on a phone is reachable from other
  devices on the same network, which is worth knowing before demonstrating it on café wifi.
- No licence has been chosen for this project yet. Add a `LICENSE` file before publishing it
  anywhere; `packaging/arch/PKGBUILD` says `custom` until then.
