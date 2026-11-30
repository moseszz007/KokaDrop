import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	kotlin("jvm")
	id("org.jetbrains.kotlin.plugin.compose")
	id("org.jetbrains.compose")
}

kotlin {
	jvmToolchain(17)
	compilerOptions {
		jvmTarget.set(JvmTarget.JVM_17)
	}
}

dependencies {
	implementation(project(":core"))
	implementation(compose.desktop.currentOs)
	implementation(compose.material3)
	implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
}

compose.desktop {
	application {
		mainClass = "io.github.moseszz007.kokadrop.desktop.MainKt"

		nativeDistributions {
			targetFormats(TargetFormat.Msi, TargetFormat.Exe)
			packageName = "KokaDrop"
			packageVersion = "1.0.0"
			description = "KokaDrop — быстрая передача файлов и папок по локальной сети"
			vendor = "KokaDrop"

			windows {
				menuGroup = "KokaDrop"
				shortcut = true
				dirChooser = true
				upgradeUuid = "6B1F3A7C-4D22-4E98-9A31-0C7B5E2F8D11"
			}
		}
	}
}
