plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    // namespace (pacote do código Kotlin) continua com.gabigod.volt
    namespace = "com.gabigod.volt"
    compileSdk = 34

    // Assinatura ESTÁVEL: mesma chave em todos os builds (keystore/volt.p12).
    // É a chave com que o APK já instalado no aparelho foi assinado.
    // Se a chave mudar, o Android recusa a atualização:
    // INSTALL_FAILED_UPDATE_INCOMPATIBLE / "assinaturas não correspondem".
    signingConfigs {
        create("release") {
            storeFile = file("../keystore/volt.p12")
            storeType = "PKCS12"
            storePassword = "volt1234"
            keyAlias = "volt"
            keyPassword = "volt1234"
        }
    }

    defaultConfig {
        // applicationId PRECISA ser o mesmo do app já instalado,
        // senão o Android trata como app novo ("já está instalado" /
        // instala uma segunda cópia). Antes era com.gabigod.volt.
        applicationId = "com.gabigod.voltbattery"
        minSdk = 24
        targetSdk = 34
        // versionCode sempre crescente. O APK instalado é o 1000.
        // No CI vem de VERSION_CODE (1001 + run_number); local usa 1001.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1001
        versionName = "1.2.1"
    }

    buildTypes {
        debug {
            // debug também assina com a chave estável, para o APK gerado
            // pelo CI poder atualizar o app instalado.
            signingConfig = signingConfigs.getByName("release")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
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
