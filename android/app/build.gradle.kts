plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.gabigod.volt"
    compileSdk = 34

    // Assinatura ESTÁVEL (debug.keystore versionado no repo).
    // Sem isso, cada build do CI gera uma chave nova e o Android recusa
    // atualizar por cima: "App não instalado / pacote em conflito"
    // (INSTALL_FAILED_UPDATE_INCOMPATIBLE — assinatura diferente da instalada).
    // É a chave de DEBUG padrão do Android (senha "android"), não é segredo.
    signingConfigs {
        create("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    defaultConfig {
        applicationId = "com.gabigod.volt"
        minSdk = 24
        targetSdk = 34
        // versionCode PRECISA aumentar a cada build, senão o Android diz
        // "já está instalado" e não atualiza por cima.
        // No CI vem de VERSION_CODE (1000 + run_number); local usa 1000.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1000
        versionName = "1.1"
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Sem dependências externas: WebView + APIs nativas do Android
}
