package id.kalupi.navigation

enum class Destination(val route: String, val label: String) {
    HOME("home", "Home"), ACTIVITY("activity", "Activity"), PLAN("plan", "Plan"), INSIGHTS("insights", "Insights");

    companion object {
        fun forRoute(route: String?): Destination = values().firstOrNull { it.route == route } ?: HOME
    }
}

fun selectedDestination(route: String?): Destination = Destination.forRoute(route)

const val SETTINGS_ROUTE: String = "settings"
const val DEBTS_ROUTE: String = "debts"
const val GOALS_ROUTE: String = "goals"
const val IMPORT_ROUTE: String = "import"
const val QUARANTINE_ROUTE: String = "quarantine"
const val LISTENER_SETUP_ROUTE: String = "listener-setup"
const val BACKUP_ROUTE: String = "backup"
