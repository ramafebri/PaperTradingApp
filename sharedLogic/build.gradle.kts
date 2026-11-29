import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.kotlinxSerialization)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.detekt)
    id("org.jetbrains.kotlinx.kover")
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "SharedLogic"
            isStatic = true
        }
    }
    android {
        namespace = "org.trading.project.sharedLogic"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
    }
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.datetime)
            api(libs.bignum)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.websockets)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.sqldelight.runtime)
            implementation(libs.sqldelight.coroutines.extensions)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.sqldelight.android.driver)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.sqldelight.native.driver)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
    sourceSets.named("androidHostTest") {
        dependencies {
            implementation(libs.mockk)
            implementation(libs.sqldelight.sqlite.driver)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}

// The JVM SQLite driver used by androidHostTest has one shared connection, while the
// stores run every database call on Dispatchers.Default. Two overlapping transactions
// on that connection make SQLDelight's driver throw before it begins, which leaks a
// phantom transaction on the worker: later writes auto-commit one statement at a time
// and their change notifications are deferred to it forever. One scheduler thread keeps
// database access serialized, matching what the shared connection can actually do.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    systemProperty("kotlinx.coroutines.scheduler.core.pool.size", "1")
}

detekt {
    buildUponDefaultConfig = true
    parallel = true
    // Report-only for now: do not fail the build on existing findings.
    ignoreFailures = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    source.setFrom(files("src"))
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    reports {
        html.required.set(true)
        xml.required.set(true)
        sarif.required.set(true)
    }
}

kover {
    reports {
        filters {
            excludes {
                classes(
                    "org.trading.project.data.persistence.PaperTradingDatabase*",
                    "org.trading.project.data.persistence.sharedlogic.*",
                    "org.trading.project.data.persistence.*Queries*",
                    "org.trading.project.data.persistence.Candle*",
                    "org.trading.project.data.persistence.Candle_cache*",
                    "org.trading.project.data.persistence.Cash_flow*",
                    "org.trading.project.data.persistence.Equity_point*",
                    "org.trading.project.data.persistence.Equity_snapshot*",
                    "org.trading.project.data.persistence.Limit_order*",
                    "org.trading.project.data.persistence.Trade*",
                    "org.trading.project.data.persistence.Wallet*",
                    "*.BuildConfig",
                    "*.R",
                    "*.R$*",
                )
            }
        }
    }
}

sqldelight {
    databases {
        create("PaperTradingDatabase") {
            packageName.set("org.trading.project.data.persistence")
            srcDirs("src/commonMain/sqldelight")
            schemaOutputDirectory.set(file("src/commonMain/sqldelight/databases"))
            verifyMigrations.set(true)
        }
    }
}
