# tcirviz

An interactive explorer for **TC**, TornadoVM's kernel compiler. Type a Java kernel and watch
it become GPU code, one stage at a time. You can follow any line, bytecode or IR value through
every stage to the CUDA, OpenCL, Metal or HIP statement it ends up in.

```
tornado --tcirviz [MyKernels.java]
```

It opens `http://127.0.0.1:7878/` in the browser. Compilation is headless, so no GPU is needed.

![Following a value from Java to CUDA](docs/img/follow-a-value.png)

## What it shows

| | |
|---|---|
| **Java** | An editor with seventeen examples: @Parallel loops, KernelContext (thread ids, local memory, barriers, atomics) and TileContext. Lines that reach the generated code are marked in the gutter. |
| **Bytecode** | What `javac` produced, with each bytecode index (bci) tied to its Java line. |
| **TC IR** | Shown after every pipeline stage (frontend, inline, specialise, parallel loops, legality, ABI lowering, ...) and after **every optimisation pass** (canonicalize, cfg-simplify, dce, unroll, gvn, licm, math-peepholes), with the IR size and time of each. |
| **Structured IR** | The kernel after SSA destruction and control-flow structuring: if/while/break, still target-neutral. |
| **Target code** | CUDA C++, OpenCL C, Metal Shading Language or HIP C++, exactly as the TornadoVM runtime would install it. |
| **PTX and SASS** | On CUDA: the target code compiled by NVRTC as the runtime compiles it, then disassembled, with registers, spills and shared memory per kernel. Each instruction is tied to its Java line. |

**Follow anything.** Click a Java line, a bytecode, an IR value (`%x`) or a line of target code:
- Every pane highlights what belongs to it: the lines that define it, the lines that use it, and the lines from the same Java line.
- The **Journey** bar lists its path. It says where the value is created, which pass changes it, and which one removes or *replaces* it (ABI lowering turns `%x = array.load` into `%x = load`; the trail continues). It ends at the target-code lines that use it.

**Diff any stage.** Δ marks what a stage or pass added, changed or removed against the previous one.
Lines are matched by instruction identity, not by text.

**See the control flow.** ⧉ draws the IR as a control-flow graph:
- blocks are boxes;
- branches are arrows, with the true and false edges of `cond_br` labelled T and F;
- loop back-edges are drawn in orange.

Combined with Δ, it shows what a pass did to the graph.

**Import your own kernels.** *Import .java…* loads a `.java` file from your disk, or drop one on
the Java pane. Any TornadoVM kernel works: `@Parallel` loops, `KernelContext` or `TileContext`. A
file can also be given at start: `tornado --tcirviz MyKernels.java`.

**Open a real application.** `tornado --tcirviz --params "--classpath app.jar --sourcepath src/main/java"`
adds *Open class…*, which lists the application's classes and opens their kernel methods. Sources
are also found in a `*-sources.jar` next to the jar. Without sources, the class file itself is
compiled. For example, GPULlama3's `TransformerComputeKernelsLayered` (50 kernels) opens with its
source, and 48 of its kernels compile under the default argument sizes. The other two report
TC-E4014: their local arrays exceed the 48 KB of shared memory at those sizes.

**Learn as you go.** Each stage and pass has a one-paragraph explanation, and hovering an opcode
explains it. Values show their type, origin (Java line and bci), and where they are created and
removed.

**Specialise like the runtime.** TornadoVM compiles every task for its actual arguments. The
*Arguments* row sets array lengths, scalar values and object sizes, so you can see constant loop
bounds and folded sizes appear. Object arguments such as `Matrix2DFloat` are built for real, and
their device layouts come from the runtime's own `FieldLayout`, exactly as when a kernel runs.

**Targets.** Switch between CUDA (with the compute capability, fp64 and fp16 as options), OpenCL,
Metal and HIP (with the GPU architecture as an option). See [docs/architecture.md](docs/architecture.md) for adding a target.

**TileContext kernels** compile to CUDA Tile C++, so they are shown on CUDA whichever target is
selected. The *Tiles* stage gives every view and tile its static shape (`tileview<F16, 32, 32>`,
`tile<F32, 32, 32>`), and hovering a `tile.*` op explains it. Their int arguments start unknown, so
the views keep symbolic extents; set them to see sizes fold. Try the *TileMatmul* example, or the
SDK's own (`tornado-examples/.../examples/tile/`). *TileRowSums* shows when a load or store is
masked: only when every extent of the view is a constant the tile shape divides does TC keep the
plain form (set `rows` to 64 and `columns` to 100, then 256).

**FP8 tiles** need compute capability 9.0. On a lower one TC refuses them (TC-E4011), and a notice
offers to compile for the capability the message names. *TileFP8* shows how FP8 operations widen to
float and round back with `ct::element_cast`.

**MathDx Tile.** `TileContext.solver()`, `blas()` and `fft()` compile to cuSolverDx, cuBLASDx and cuFFTDx
calls inside the tile kernel. Try *TileMathDx*. PTX for these needs CUDA 13.5 and the MathDx Tile package.

**Kernels launched from the GPU.** `KernelContext.launch` (CUDA Dynamic Parallelism) compiles the
child into the same CUDA module as a kernel of its own, listed by the function selector; the parent's
CUDA source shows the `child<<<grid, block>>>` launch and its check. Try *DynamicParallelism*: one
parent thread per row of a ragged matrix launches a grid sized to that row. OpenCL, Metal and HIP refuse
it (TC-E4016). The kernel picker lists public methods first, so it opens on the entry point.

**PTX and SASS.** On CUDA, two more steps follow the target source: the PTX NVRTC makes of it
(through the SDK's own binding and the runtime's default options; `-rdc=true` for kernels that
launch kernels) and the SASS of an `sm_XX` cubin (`nvdisasm`), headed by `cuobjdump -res-usage`. The
status line gives registers, spills and shared memory. PTX `.loc` and SASS line info tie each
instruction to its CUDA line, and so to its Java line: following a Java line or an IR value
highlights its machine code. PTX needs NVRTC; SASS also needs the CUDA toolkit; neither needs a GPU.
Without them the step says what is missing. TileContext kernels need a CUDA 13 toolkit (`cuda_tile.h`).

**Array sizes.** The status line says whether the kernel reads an array length. One that does not
(it takes its sizes as arguments) compiles once for every array size when its plan uses
`withDynamicShapes()`; one that does is specialised on the lengths it runs with.

| | |
|---|---|
| ![ABI lowering diff](docs/img/abi-diff.png) | ![OpenCL, dark theme](docs/img/opencl-dark.png) |

## Install

You need a TornadoVM SDK 8.3.1 or newer, built from [beehive-lab/TornadoVM](https://github.com/beehive-lab/TornadoVM)
(`develop`, whose compiler is TC), and JDK 21 or newer. Tested against `develop` at fcac1de (8.3.2-dev) with JDK 21 and the 8.3.1 release with JDK 25,
on CUDA, OpenCL, Metal and HIP. Build it for the SDK you use: a `jdk21` SDK needs JDK 21, a `jdk22plus`
one JDK 22 or newer.

```bash
source ~/TornadoVM/setvars.sh               # TORNADOVM_HOME, JAVA_HOME
./install.sh                                # builds build/tcirviz.jar and copies it into the SDK
tornado --tcirviz                           # or: tornado --tcirviz MyKernels.java
tornado --tcirviz --params "--port 9000 --no-open"
```

Without the launcher, run `bin/tcirviz [File.java] [--port N] [--no-open]`. To print the trace as
JSON for scripts, run `bin/tcirviz --json File.java [--method m] [--backend cuda|opencl|metal|hip] [--arg name=value ...]`;
`--arg` fixes a scalar argument, as the *Arguments* row does; `--target computeCapability=90` sets a target option.

### With `java` and the SDK's argfile

The SDK's `tornado-argfile` holds the JVM options a TornadoVM application runs with (module path,
`--enable-preview`, native access). tcirviz runs with it like any other TornadoVM program, which is
how to start it from an IDE run configuration or a script with no Python launcher:

```bash
source ~/TornadoVM/setvars.sh
TCIRVIZ=$TORNADOVM_HOME/share/java/tcirviz/tcirviz.jar          # after ./install.sh (or build/tcirviz.jar)

# the UI, on an example or your own kernels
java @"$TORNADOVM_HOME/tornado-argfile" -cp "$TCIRVIZ" io.github.mikepapadim.tcirviz.TcIrViz
java @"$TORNADOVM_HOME/tornado-argfile" -cp "$TCIRVIZ" io.github.mikepapadim.tcirviz.TcIrViz MyKernels.java --port 9000

# open a real application's kernels (Open class…), with its sources
java @"$TORNADOVM_HOME/tornado-argfile" -cp "$TCIRVIZ" io.github.mikepapadim.tcirviz.TcIrViz \
     --classpath target/my-app.jar --sourcepath src/main/java

# the trace as JSON, for scripts
java @"$TORNADOVM_HOME/tornado-argfile" -cp "$TCIRVIZ" io.github.mikepapadim.tcirviz.TcIrViz \
     --json MyKernels.java --method saxpy --backend metal > saxpy.json
```

The kernels need the TornadoVM API to compile; tcirviz passes the argfile's module path to its
in-process `javac`, so nothing else goes on `-cp`. No GPU is used: compilation is headless.

There are no dependencies beyond the JDK and the SDK's jars:
- the server is the JDK's `HttpServer`, bound to loopback only;
- the UI is plain ES modules, with no CDN and no build step;
- Java is compiled in process with `javax.tools`.

## Keys

| Key | Action |
|---|---|
| `Ctrl+Enter` | compile |
| `←` / `→` | step pane A through the pipeline |
| `Shift`-click a chip | open the stage in the right pane |
| `Esc` | clear the selection |
| `?` | help |

## Test

```bash
./test.sh
```

It compiles every example for CUDA, OpenCL, Metal and HIP and validates each trace with
`tools/check-trace.py`: every stage kind is present, lines are linked and values are known. When
Chrome and Node are available, it also drives the UI headlessly (`tools/ui-check.mjs`, over the
DevTools protocol) and fails on any console error. Chrome is found as `google-chrome`, `chromium`,
the macOS application, or `$CHROME`.

## How it works

TC exposes a `TcTrace` hook. It receives the compiler's live IR after every stage and pass, plus
the structured kernel and the emitted source with per-line origins. Passes change the IR in place,
so an instruction keeps its object identity from stage to stage. tcirviz gives each one an id the
first time it sees it. Every printed line then records the ids it defines and uses, its Java line
and its bci, and that is all the UI needs to link panes.

Details are in [docs/architecture.md](docs/architecture.md).

## Run with JBang

[JBang](https://www.jbang.dev) builds and runs tcirviz straight from the sources, with no
`./build.sh` or `./install.sh`. `tcirviz.java` at the root of the repository is the JBang entry
point. The TC compiler comes from your TornadoVM SDK, so pass its jars with `--cp`. From a clone
of this repository:

```bash
source ~/TornadoVM/setvars.sh                # TORNADOVM_HOME and JAVA_HOME (JDK 21+)
TORNADO_CP="$TORNADOVM_HOME/share/java/tornado/*"

jbang --cp "$TORNADO_CP" tcirviz.java                      # the UI
jbang --cp "$TORNADO_CP" tcirviz.java MyKernels.java       # the UI, on your own kernels
jbang --cp "$TORNADO_CP" tcirviz.java --port 9000 --no-open
jbang --cp "$TORNADO_CP" tcirviz.java --json MyKernels.java --backend metal > trace.json
```

The first run compiles tcirviz into JBang's cache (about a second); later runs start straight away.

## License

Apache License 2.0: see [LICENSE](LICENSE) and [NOTICE](NOTICE). Copyright (c) 2026, Michalis Papadimitriou.
The TornadoVM SDK that tcirviz runs against is not included and keeps its own licenses.
