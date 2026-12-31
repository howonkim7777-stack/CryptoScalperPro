set -euo pipefail
src="$1"
gen="$2"
temp="$(mktemp -d)"
trap 'rm -rf "$temp"' EXIT
# Original tests against the integrated pure implementation. CL stays binary-serialization compatible.
for mod in sp sb; do
  mkdir -p "$temp/$mod"
  cp -r "$src/$mod/tests/." "$temp/$mod/"
  find "$temp/$mod" -name '*.java' -exec sed -i "s/com.scalper.pro/com.quantlab.$mod/g" {} +
done
sp="$gen/app/src/main/java/com/quantlab/sp"
sb="$gen/app/src/main/java/com/quantlab/sb"
cl="$gen/app/src/main/java/com/crosslab/swingauto"
mkdir -p "$temp/ema" "$temp/r1" "$temp/sbtest" "$temp/cltest" "$temp/quiet"
for file in Ema2099SelfTest AlertPolicy125SelfTest; do sed "s/com.scalper.pro/com.quantlab.sp/g" "$src/sp/app/src/test/java/com/scalper/pro/$file.java" > "$temp/$file.java"; done
javac -d "$temp/ema" "$sp/Ema2099.java" "$temp/Ema2099SelfTest.java"
gzip -dc "$src/sp/app/src/test/resources/ema2099-replay.tsv.gz" > "$temp/ema.tsv"
java -cp "$temp/ema" com.quantlab.sp.Ema2099SelfTest "$temp/ema.tsv"
javac -d "$temp/ema" "$sp/AlertPolicy125.java" "$temp/AlertPolicy125SelfTest.java"
java -cp "$temp/ema" com.quantlab.sp.AlertPolicy125SelfTest
curl --fail --silent --show-error --location --retry 3 https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$temp/json.jar"
# R1 tests use the exact integrated strategy except its file-path adapter, replaced by original context accessor for test stub.
sed 's/com.quantlab.paper.LabRuntime.dir(ctx,"sp")/ctx.getFilesDir()/g' "$sp/Strategy123.java" > "$temp/Strategy123.java"
javac -cp "$temp/json.jar" -d "$temp/r1" "$temp/sp"/r1stubs/android/content/*.java "$temp/sp"/r1stubs/com/scalper/pro/*.java "$sp/Ema2099.java" "$temp/Strategy123.java" "$temp/sp/R1SelfTest.java"
java -cp "$temp/json.jar:$temp/r1" com.quantlab.sp.R1SelfTest
javac -d "$temp/sbtest" "$sb/SwingSignal.java" "$sb/SwingRisk.java" "$temp/sb/SwingSignalTest.java" "$sb/L2Signal.java" "$temp/sb/L2SignalTest.java"
java -cp "$temp/sbtest" com.quantlab.sb.SwingSignalTest
java -cp "$temp/sbtest" com.quantlab.sb.L2SignalTest
javac -d "$temp/cltest" "$cl"/{Engine,AlertPolicy,StateTransfer,ResearchStats,MarketDiagnostics,AlertRouting}.java "$src/cl/tests"/{EngineTest,R2Test,Upgrade102Test,Upgrade103Test,Backup103Fixture}.java
java -cp "$temp/cltest" com.crosslab.swingauto.EngineTest
java -cp "$temp/cltest" com.crosslab.swingauto.R2Test
# Real legacy source serialization round-trip with exact prior source.
mkdir "$temp/old102" "$temp/old102classes"
git fetch --depth=1 origin a0ab2eb9edb9860231e2d15b241da2cbd96468e0
for file in Engine StateTransfer ResearchStats; do git show FETCH_HEAD:app/src/main/java/com/crosslab/swingauto/$file.java > "$temp/old102/$file.java"; done
javac -d "$temp/old102classes" "$temp/old102/"*.java "$src/cl/tests/Backup103Fixture.java"
java -cp "$temp/old102classes" com.crosslab.swingauto.Backup103Fixture "$temp/old102.clstate"
java -cp "$temp/cltest" com.crosslab.swingauto.Upgrade103Test "$temp/old102.clstate"
for mod in sp sb cl; do
 if [ "$mod" = cl ]; then p="$cl"; t="$src/cl/tests"; name=com.crosslab.swingauto; else p="$gen/app/src/main/java/com/quantlab/$mod"; t="$temp/$mod";name="com.quantlab.$mod"; fi
 javac -d "$temp/quiet" "$p/QuietAlertPolicy.java" "$t/QuietPolicySelfTest.java"
 java -cp "$temp/quiet" "$name.QuietPolicySelfTest"
done
javac -d "$temp/quiet" "$gen/app/src/main/java/com/quantlab/paper/MarketHub.java" ql/MarketHubTest.java
java -cp "$temp/quiet" com.quantlab.paper.MarketHubTest

javac -d "$temp/quiet" "$gen/app/src/main/java/com/quantlab/paper/PerformanceStats.java" ql/PerformanceStatsTest.java
java -cp "$temp/quiet" com.quantlab.paper.PerformanceStatsTest
javac -d "$temp/sbtest" "$sb/Lab103Risk.java" "$sb/Lab103Signal.java" "$sb/L2Signal.java" ql/QL103Test.java
java -cp "$temp/sbtest" com.quantlab.sb.QL103Test
