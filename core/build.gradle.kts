import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	kotlin("jvm")
	kotlin("plugin.serialization")
}

// Ядро общее для Windows и Android, поэтому байткод держим на уровне Java 8
// и используем только API, доступные на Android 8.0+ (API 26).
java {
	sourceCompatibility = JavaVersion.VERSION_1_8
	targetCompatibility = JavaVersion.VERSION_1_8
}

kotlin {
	compilerOptions {
		jvmTarget.set(JvmTarget.JVM_1_8)
	}
}

dependencies {
	api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
	api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

	testImplementation(kotlin("test-junit"))
}
