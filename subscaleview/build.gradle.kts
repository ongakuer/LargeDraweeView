plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
    alias(libs.plugins.nmcp)
    signing
}

android {
    namespace = "com.davemorrissey.labs.subscaleview"

    compileSdk {
        version = release(libs.versions.sdk.compile.get().toInt()) {
            minorApiLevel = 2
        }
    }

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

dependencies {
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.exifinterface)
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                groupId = "me.relex"
                artifactId = "subsampling-scale-image-view"
                version = libs.versions.subsampling.scale.image.get()
                from(components["release"])

                pom {
                    name = "Subsampling Scale Image View"
                    description = "Fork From https://github.com/davemorrissey/subsampling-scale-image-view"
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
