plugins {

    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)

}

android {

    namespace = "com.baidaidai.nativesend.data"
    compileSdk = 37
    defaultConfig {

        minSdk = 28
        consumerProguardFiles("consumer-rules.pro")

    }
    compileOptions {

        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11

    }
    packaging {

        resources.excludes += setOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/DEPENDENCIES")

    }

}

dependencies {

    implementation(libs.kotlin.result)
    implementation(project(":domain"))
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.documentfile)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.android)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty) {

        // HTTP/1.1 服务端不需要桌面平台的 QUIC 原生库。
        exclude(
            group = "io.netty",
            module = "netty-codec-native-quic",
        )

    }
    implementation(libs.ktor.io)
    // 仅补齐 Netty 的可选 JNI 接口类型，不引入桌面平台原生库。
    implementation(libs.netty.tcnative.classes)
    implementation(libs.bouncycastle)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata.jvm)

}
