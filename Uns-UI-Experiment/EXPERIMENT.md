# Uns UI experiment

This is a separate copy of Uns 0.19.4 for experimenting with the interface.
Open this folder as the project in Claude Code:

`E:\SKYBLOCK\Uns-UI-Experiment`

The original project remains in `E:\SKYBLOCK`. Changes in this folder do not
change its source files.

To build from PowerShell in this folder:

```powershell
.\build-experiment.ps1
```

The resulting mod is written to this folder's `build\libs` directory.
The build uses the included Java and Gradle tools and the local dependency cache.
If a dependency is missing from the cache, run Gradle without `--offline`.
