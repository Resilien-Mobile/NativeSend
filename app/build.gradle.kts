plugins {

    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)

}

android {

    namespace = "com.baidaidai.nativesend"
    compileSdk {

        version = release(37)

    }
    defaultConfig {

        applicationId = "com.baidaidai.nativesend"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

    }
    // 本地签名材料由项目维护者保管，其他工作区没有密钥时仍可构建 Debug。
    val releaseKeyStore = rootProject.file("NativeSend.jks")
    val releasePasswordFile = rootProject.file("key.txt")
    if (releaseKeyStore.isFile && releasePasswordFile.isFile) {

        signingConfigs.create("nativeSendRelease") {

            val releasePassword = releasePasswordFile
                .readText()
                .trim()
            storeFile = releaseKeyStore
            storePassword = releasePassword
            keyAlias = "NativeSend"
            keyPassword = releasePassword

        }

    }

    buildTypes {

        release {

            signingConfig = signingConfigs.findByName("nativeSendRelease")

            optimization {

                enable = true

            }

        }

    }
    compileOptions {

        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11

    }
    buildFeatures {

        compose = true

    }
    packaging {

        resources.merges += "META-INF/io.netty.versions.properties"

        resources.excludes += setOf(
            "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            "META-INF/DEPENDENCIES",
            "META-INF/INDEX.LIST",
            "META-INF/services/reactor.blockhound.integration.BlockHoundIntegration",
        )

    }

}

dependencies {

    implementation(project(":application"))
    implementation(project(":data"))
    implementation(project(":core"))
    implementation(project(":ui"))
    implementation(project(":service"))
    implementation(project(":domain"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlin.result)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata.jvm)

}
