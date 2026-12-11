plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.nmcp)
    `maven-publish`
    signing
}

android {
    namespace = "me.relex.largeimage"

    compileSdk = libs.versions.sdk.compile.get().toInt()

    defaultConfig {
        minSdk = libs.versions.sdk.min.get().toInt()
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro"
            )
        }
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
            withJavadocJar()
        }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.exifinterface)
    implementation(libs.fresco)
    compileOnly(libs.fresco.animated.gif)
    compileOnly(project(":subscaleview"))
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                groupId = "me.relex"
                artifactId = "large-drawee-view"
                version = libs.versions.large.drawee.view.get()
                from(components["release"])

                pom {
                    name = "LargeDraweeView"
                    description = "Large image display widget for Fresco"
                    inceptionYear = "2024"
                    url = "https://github.com/ongakuer/LargeDraweeView"
                    licenses {
                        license {
                            name = "The Apache License, Version 2.0"
                            url = "http://www.apache.org/licenses/LICENSE-2.0.txt"
                            distribution = "http://www.apache.org/licenses/LICENSE-2.0.txt"
                        }
                    }
                    developers {
                        developer {
                            id = "ongakuer"
                            name = "Relex"
                            url = "https://github.com/ongakuer"
                        }
                    }
                    scm {
                        url = "https://github.com/ongakuer/LargeDraweeView"
                        connection = "scm:git:git://github.com/ongakuer/LargeDraweeView.git"
                        developerConnection = "scm:git:ssh://git@github.com/ongakuer/LargeDraweeView.git"
                    }
                }
            }
        }
    }

    signing {
        sign(publishing.publications["release"])
    }
}
