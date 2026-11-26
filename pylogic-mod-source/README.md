# PyLogic — Python Console for Mindustry (v8, build 154+)

Block **Python Console** (2x2, logic category, researched after Micro Processor). Programs are written in Python.

## Build
- Desktop: `gradle wrapper` (once, needs Gradle 7+/JDK 17), then `./gradlew jar` -> `build/libs/pyLogicDesktop.jar` (name: `pylogicDesktop.jar`).
- Android: set `ANDROID_HOME`, then `./gradlew deploy` -> `build/libs/pylogic.jar` (desktop + dex).
- Install: put the jar into the game's `mods` folder.

## Runtimes (PyRuntime)
- `MiniPy` (default): built-in subset of Python. No classes/lambda/slices/f-strings/kwargs.
- `JythonRuntime`: put `jython-standalone.jar` into `<game data>/mods/pylogic/` and set setting `pylogic-jython` = true. Desktop only; falls back to MiniPy on error.

## Language
Define `setup()` (once) and `loop()` (every cycle), or write a plain script re-run every cycle. Only `math` and `random` may be imported; eval/exec/open/__import__/os/sys etc. are rejected. Limits: 8000 chars of code, instructions-per-tick budget, 40 ms timeout.

## API
See the in-game "API help" button; examples in `examples/*.py` and the "Examples" button.

## Known limitations
- Not compiled/tested in-game by the author (see answer notes): API names are written against v146 and checked against the v8 migration guide; target is 154+.
- `draw_text` is unsupported (display has no text command in v8).
- Logs are visible only on the host/server. Only `state` (numbers/bools/strings) is persisted; top-level variables are not.
- Editor: highlighted preview is a separate pane (Arc TextArea cannot colour text in place); no monospace font guarantee.
- Jython: instruction limit via sys.settrace; untested.
