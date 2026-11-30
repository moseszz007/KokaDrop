import org.gradle.api.initialization.resolve.RepositoriesMode
import java.io.File

pluginManagement {
	repositories {
		google()
		mavenCentral()
		gradlePluginPortal()
		maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
	}
}

dependencyResolutionManagement {
	repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
	repositories {
		google()
		mavenCentral()
		maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
	}
}

rootProject.name = "KokaDrop"

include(":core")
include(":desktop")

// Модуль Android подключается только при наличии SDK.
// Иначе AGP падает на этапе конфигурации и ломает сборку Windows-клиента.
val hasAndroidSdk = System.getenv("ANDROID_HOME") != null ||
	System.getenv("ANDROID_SDK_ROOT") != null ||
	File(settingsDir, "local.properties").exists()

if (hasAndroidSdk) {
	include(":androidApp")
} else {
	logger.lifecycle("KokaDrop: Android SDK не найден, модуль :androidApp пропущен (доступны :core и :desktop)")
}
