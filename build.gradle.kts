plugins {
    // this is necessary to avoid the plugins to be loaded multiple times
    // in each subproject's classloader
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.googleServices) apply false
    alias(libs.plugins.firebaseCrashlytics) apply false
    alias(libs.plugins.kover)
}

dependencies {
    kover(project(":app"))
    kover(project(":sharedLogic"))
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
        total {
            html { onCheck = false }
            xml { onCheck = false }
            log { onCheck = false }
        }
    }
}
