plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.parcelize) apply false
    alias(libs.plugins.nmcp) apply false
    alias(libs.plugins.nmcp.aggregation)
}

nmcpAggregation {
    centralPortal {
        username = providers.gradleProperty("mavenCentralUsername").get()
        password = providers.gradleProperty("mavenCentralPassword").get()
        publishingType = "USER_MANAGED"
    }
}

dependencies {
    nmcpAggregation(project(":largeimage-core"))
    nmcpAggregation(project(":largeimage-fresco"))
    nmcpAggregation(project(":largeimage-coil"))
    nmcpAggregation(project(":largeimage-compose"))
    nmcpAggregation(project(":subscaleview"))
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
