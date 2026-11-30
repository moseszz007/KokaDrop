# Правила ProGuard/R8 для KokaDrop

# kotlinx.serialization: сгенерированные сериализаторы
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

-keepclassmembers class io.github.moseszz007.kokadrop.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.moseszz007.kokadrop.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Модели протокола читаются через сгенерированные сериализаторы
-keep,includedescriptorclasses class io.github.moseszz007.kokadrop.core.**$$serializer { *; }
-keepclassmembers class io.github.moseszz007.kokadrop.core.** {
    *** Companion;
}

# Сервисы и ресиверы создаются системой по имени
-keep class io.github.moseszz007.kokadrop.android.service.** { *; }
