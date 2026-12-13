# AsciiPanel (vendored)

Metamagic's rendering library is AsciiPanel by Trystan Spangler.
It is not published to Maven Central under a stable coordinate, so its
sources are vendored here, pinned to upstream commit
`1dda637edb6fea9d019bc2b921b4dd2a6ffac9f0` (2024-11-12):

- Upstream: https://github.com/trystan/AsciiPanel
- License: MIT — see `LICENSE.md` in this directory (unchanged).
- Sources: `src/main/java/asciiPanel/` (4 classes, unmodified)
- Fonts: `src/main/resources/cp437_*.png` etc. (loaded from classpath root)

Compiled into Metamagic via `build-helper-maven-plugin` in `pom.xml`.
Per `LICENSE.md` §4, this third-party material remains subject to its
own (MIT) license; the Metamagic-3302 License does not relicense it.
To upgrade: replace the sources + fonts + license from a newer upstream
commit and update the hash above.
