# Third-party software

The project license covers original Action Hub code. Dependencies and build tools retain their respective licenses. This inventory highlights the main components and does not replace the licenses and notices accompanying each distribution.

|Component|Purpose|Upstream terms|
|---|---|---|
|Gradle wrapper 8.14.9|Build bootstrap, including scripts and wrapper JAR|[Apache 2.0](LICENSES/Apache-2.0.txt) and [Gradle notices](https://github.com/gradle/gradle/blob/v8.14.9/LICENSE)|
|Kotlin and kotlinx.coroutines|Language runtime and structured concurrency|[Kotlin](https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt) and [coroutines](https://github.com/Kotlin/kotlinx.coroutines/blob/master/LICENSE.txt)|
|AndroidX, including Compose, CameraX, DataStore and Room|Android user interface, camera and persistence|[AndroidX licenses](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt)|
|ZXing Core|Local barcode decoding|[Apache 2.0](https://github.com/zxing/zxing/blob/master/LICENSE)|
|JUnit 4|Tests|[Eclipse Public License 1.0](https://github.com/junit-team/junit4/blob/main/LICENSE-junit.txt)|

Before redistributing binaries, review the resolved dependency graph and include applicable licenses and notices. Use `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` to inspect the runtime dependencies.
