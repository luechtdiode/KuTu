import BuildUtils.*
import JpackageUtils.*
import JpackageExecutor.*

import scala.collection.immutable.Seq

ThisBuild / scalaVersion := "3.10.1"
ThisBuild / organization := "ch.seidel"
ThisBuild / version := "2.4.4"

// logLevel := Level.Error

name := "KuTu"

// library versions (from pom properties)
val scalafxV     = "27.0.0-R39"
val javafxV      = "27-ea+21" // current issues with macos - see https://youtrack.jetbrains.com/articles/SUPPORT-A-860/How-to-fix-JavaFX-running-crash-issue-NSInternalInconsistencyException-on-macOS?_gl=1*173yxy7*_ga*NTcyODg1ODk1LjE3NjczMDM1MTc.*_ga_9J976DJZ68*czE3NjczMDM1MTYkbzEkZzAkdDE3NjczMDM1MTgkajYwJGwwJGgw*_gcl_au*MjI4ODI3MTEwLjE3NjczMDM1MTk.*FPAU*MjI4ODI3MTEwLjE3NjczMDM1MTk.&_cl=MTsxOzE7V0dydFNwb0tnM2w0eHZuUUdzMUxiVjFYS1JaV3NIQjNMQmxKcHViMUtaUDNRYjlkcFFjUjBaa0NVczdwOWZtbjs=
                              // 25.0.1 runs stable on macOS but has other issues with Treetable JavaFX controls
val pekkoHttpV   = "1.4.2"
val pekkoV       = "1.7.1"
val slickV       = "3.6.1"
val scalatestV   = "3.3.0-SNAP4"
val gatlingV     = "3.16.0"
val slf4jV       = "2.0.20"
val logbackV     = "1.6.10"

// Ensure Java compiler options match the project's target
ThisBuild / javacOptions ++= Seq("-source", "25", "-target", "25")

// Resolvers: include Sonatype snapshots because project uses SNAP dependencies
resolvers ++= Seq(
  Resolver.mavenCentral,
  "Sonatype OSS Snapshots" at "https://oss.sonatype.org/content/repositories/snapshots/"
)

// Compiler options (inspired by scala-maven-plugin args)
Compile / scalacOptions ++= {
  val base = Seq(
    "-unchecked",
    "-deprecation",
    "-explaintypes",
    "-feature",
    "-language:implicitConversions",
    "-language:postfixOps",
    "-language:existentials"
  )
  base
}

// Prefer Java then Scala compilation order (to match maven config)
Compile / compileOrder := CompileOrder.JavaThenScala

// JVM options for forked runs/tests
Test / fork := true // FIXME ev. auf false stellen, wenn die Tests nicht funktionieren.
Test / parallelExecution := false
Test / javaOptions ++= Seq(
  "-server",
  "-Xss2m",
  "-XX:+UseParallelGC",
  "-XX:MaxInlineLevel=20",
  "--add-opens=java.base/java.lang=ALL-UNNAMED",
  "--add-opens=java.base/java.lang.invoke=ALL-UNNAMED",
  "--add-opens=java.base/java.net=ALL-UNNAMED",
  "--add-opens=java.base/java.nio=ALL-UNNAMED",
  "--add-opens=java.base/java.time=ALL-UNNAMED",
  "--add-opens=java.base/java.util=ALL-UNNAMED",
  "--add-opens=java.base/java.util.concurrent.atomic=ALL-UNNAMED",
  "--add-opens=java.base/sun.nio.ch=ALL-UNNAMED",
  "--add-opens=java.base/sun.util.calendar=ALL-UNNAMED",
  "--add-opens=java.base/java.math=ALL-UNNAMED",
  "--enable-native-access=ALL-UNNAMED"
)

// Basic dependency translation (try to keep the same artifacts where possible)
libraryDependencies ++= Seq(
  // ScalaFX (cross-built)
  "org.scalafx" %% "scalafx" % scalafxV,

  // Pekko / Pekko-HTTP
  "org.apache.pekko" %% "pekko-http" % pekkoHttpV,
  "org.apache.pekko" %% "pekko-http-spray-json" % pekkoHttpV,
  "org.apache.pekko" %% "pekko-http-xml" % pekkoHttpV,
  "org.apache.pekko" %% "pekko-http-testkit" % pekkoHttpV % Test,
  "org.apache.pekko" %% "pekko-actor" % pekkoV,
  "org.apache.pekko" %% "pekko-stream-testkit" % pekkoV % Test,
  "org.apache.pekko" %% "pekko-stream" % pekkoV,
  "org.apache.pekko" %% "pekko-cluster" % pekkoV,
  "org.apache.pekko" %% "pekko-cluster-tools" % pekkoV,

  // Slick
  "com.typesafe.slick" %% "slick" % slickV,
  "com.typesafe.slick" %% "slick-hikaricp" % slickV,

  // JSON / Jackson / Spray
  "com.fasterxml.jackson.core" % "jackson-core" % "2.23.1",
  "com.fasterxml.jackson.core" % "jackson-databind" % "2.23.1",

  // Database drivers / utils
  "org.xerial" % "sqlite-jdbc" % "3.55.0.0",
  "org.postgresql" % "postgresql" % "42.7.15",
  "com.zaxxer" % "HikariCP" % "7.1.0",

  // Utilities
  "org.slf4j" % "slf4j-api" % slf4jV,
  "ch.qos.logback" % "logback-classic" % logbackV,
  "org.apache.logging.log4j" % "log4j-to-slf4j" % "2.26.1",
  "commons-codec" % "commons-codec" % "1.23.0",
  "org.apache.commons" % "commons-lang3" % "3.22.0",
  "org.apache.commons" % "commons-text" % "1.15.0",
  "technology.tabula" % "tabula" % "1.0.5",
  "org.apache.poi" % "poi" % "6.0.1",
  "org.apache.poi" % "poi-ooxml" % "6.0.1",

  // Additional Java libraries from pom.xml
  "org.controlsfx" % "controlsfx" % "11.2.7",
  "org.apache.poi" % "poi-ooxml" % "6.0.1",
  "org.simplejavamail" % "simple-java-mail" % "9.3.13",
  "net.glxn" % "qrgen" % "1.4",
  "com.github.markusbernhardt" % "proxy-vole" % "1.0.5",
  "org.javadelight" % "delight-nashorn-sandbox" % "0.5.7",
  "org.fusesource.leveldbjni" % "leveldbjni-all" % "1.8",
  "org.iq80.leveldb" % "leveldb" % "0.12",

  // Pekko persistence & Kryo
  "org.apache.pekko" %% "pekko-persistence" % pekkoV,
  "io.altoo" %% "pekko-kryo-serialization" % "1.6.0",

  // Pekko SLF4J logging
  "org.apache.pekko" %% "pekko-slf4j" % pekkoV,

  // Prometheus metrics (via fr.davit plugin)
  ("fr.davit" %% "pekko-http-metrics-prometheus" % "2.1.0").exclude("org.scala-lang.modules", "scala-parser-combinators_2.13"),

  // Test libraries
  "org.scalatest" %% "scalatest" % scalatestV % Test,
  "junit" % "junit" % "4.13.2" % Test,
  "io.gatling.highcharts" % "gatling-charts-highcharts" % gatlingV % Test,
  "io.gatling"            % "gatling-test-framework"    % gatlingV % Test,
  // Scala 3 std lib
  "org.scala-lang" %% "scala3-library" % "3.10.1"
)

enablePlugins(GatlingPlugin)

// Add parser combinators: choose correct artifact for current scalaVersion
libraryDependencies ++= {
  Seq("org.scala-lang.modules" % "scala-parser-combinators_3" % "2.5.0")
}

// Exclude the 2.13 suffixed parser-combinators globally to avoid mixed-resolution during Scala 3 builds
excludeDependencies += ExclusionRule(organization = "org.scala-lang.modules", name = "scala-parser-combinators_2.13")

// tabula 1.0.5 (latest) pulls EOL BouncyCastle jdk15on 1.69 (replaced by jdk18on below) and slf4j-simple 1.7 (logback is the SLF4J 2 binding).
// ini4j 0.5.4 via proxy-vole 1.0.5 (latest) has no patched release (CVE-2022-41404) and is not used via Config proxy strategies.
excludeDependencies ++= Seq(
  ExclusionRule(organization = "org.bouncycastle", name = "bcmail-jdk15on"),
  ExclusionRule(organization = "org.bouncycastle", name = "bcpkix-jdk15on"),
  ExclusionRule(organization = "org.bouncycastle", name = "bcprov-jdk15on"),
  ExclusionRule(organization = "org.bouncycastle", name = "bcutil-jdk15on"),
  ExclusionRule(organization = "org.slf4j", name = "slf4j-simple"),
  ExclusionRule(organization = "org.ini4j", name = "ini4j")
)

libraryDependencies ++= Seq(
  "org.bouncycastle" % "bcmail-jdk18on" % "1.87",
  "org.bouncycastle" % "bcpkix-jdk18on" % "1.87",
  "org.bouncycastle" % "bcprov-jdk18on" % "1.87",
  "org.bouncycastle" % "bcutil-jdk18on" % "1.87"
)

// Force consistent versions for both suffixed artifacts
dependencyOverrides += "org.scala-lang.modules" % "scala-parser-combinators_3" % "2.5.0"
//dependencyOverrides += "org.scala-lang.modules" % "scala-parser-combinators_2.13" % "2.5.0"

// Security version pins (tabula 1.0.5 and leveldb 0.12 are already latest; Jackson pins also cover scala-doc-tool)
dependencyOverrides ++= Seq(
  "com.google.code.gson" % "gson" % "2.15.0",                // CVE-2022-25647
  "com.google.guava" % "guava" % "33.8.0-jre",               // CVE-2026-102554, CVE-2023-2976, CVE-2018-10237, CVE-2020-8908
  "com.fasterxml.jackson.core" % "jackson-core" % "2.23.1",
  "com.fasterxml.jackson.core" % "jackson-databind" % "2.23.1",
  "tools.jackson.core" % "jackson-core" % "3.2.3",           // GHSA-7hhh-6rmp-j9qf
  "tools.jackson.core" % "jackson-databind" % "3.2.3"        // GHSA-cxp5-3px4-pw24, GHSA-wv8q-qhhj-9h54
)

// Add JavaFX platform-specific artifacts (classifier based on OS)
libraryDependencies ++= Seq(
  ("org.openjfx" % "javafx-controls" % javafxV).classifier(BuildUtils.javafxClassifier)
)

// Task: filterApplicationConf
BuildUtils.filterApplicationConfSettings

// Task: prepareJpackage - copies the compiled jar and all dependencies (including JavaFX) into target/package/libs
// Def.uncached: side-effecting task; sbt 2.0 would otherwise serve a disk-cache hit and skip the body.
prepareJpackage := Def.uncached {
  // Extract all the necessary values using the modern slash syntax
  val log = streams.value.log
  val t = baseDirectory.value / "target"
  val packageJar = fileConverter.value.toPath((Compile / packageBin).value).toFile
  val upd = update.value

  // Call the extracted implementation function
  prepareJpackageImpl(log, t, packageJar, upd)
}

// Include scala source directories
Compile / unmanagedSourceDirectories += baseDirectory.value / "src" / "main" / "scala"
Test / unmanagedSourceDirectories += baseDirectory.value / "src" / "test" / "scala"

// JVM options for forked tests (headless TestFX)
Test / javaOptions ++= Seq(
  "-Dtestfx.robot=glass",
  "-Dtestfx.headless=true",
  "-Dprism.order=sw"
)

// ============================================================================
// Platform-specific jpackage configuration and tasks
// ============================================================================


// Def.uncached: side-effecting task; sbt 2.0 would otherwise serve a disk-cache hit and skip the body.
jpackageApp := Def.uncached {
  // Extract all the necessary values using the modern slash syntax
  val log = streams.value.log
  val baseDir = baseDirectory.value
  val targetDir = baseDirectory.value / "target"
  val sourceDir = (Compile / sourceDirectory).value
  val appVersion = version.value

  // Call the extracted implementation function
  executeJpackage(
    log,
    baseDir,
    targetDir,
    sourceDir,
    appVersion
  )
}

// Add command aliases for convenience
addCommandAlias("packageApp", "prepareJpackage; jpackageApp")

// Expose a quick run task that mirrors the main class used by maven (KuTuApp)
Compile / mainClass := Some("ch.seidel.kutu.KuTuApp")

// Enable recommended forked test reporter for better compatibility
Test / testOptions += Tests.Argument(TestFrameworks.ScalaTest, "-oD")

// Scala 3 native coverage (scala.runtime.coverage.Invoker) never creates its data dir and
// writes one measurement file per thread. sbt 2's forked test runner spawns fresh pool threads,
// so ensure scoverage-data exists before suites start to avoid FileNotFoundException/ExceptionInInitializerError.
Test / testOptions += {
  val scoverageDir = crossTarget.value / "scoverage-data"
  Tests.Setup(() => IO.createDirectory(scoverageDir))
}
