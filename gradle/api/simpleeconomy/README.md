# SimpleEconomy API snapshot

Verbatim copy of `com.simpleeconomy.api` (including `api.internal.ApiInstaller`) from
https://github.com/sennecools/SimpleEconomy at commit `70fb4f0`, MIT-licensed (see `LICENSE`).

It is pure Java with no Minecraft or loader imports. `gradle/simpleeconomy-api.gradle` compiles it separately
(task `compileSimpleEconomyApi`) only when neither `-Psimpleeconomy_jar` nor the sibling
`../SimpleEconomy` build jar is present, and adds it to `compileOnly` and `testImplementation`, so it is
never packaged into the Better-Leveling jar.

When SimpleEconomy changes its frozen API, re-copy `src/main/java/com/simpleeconomy/api/**` here and update the commit above.
