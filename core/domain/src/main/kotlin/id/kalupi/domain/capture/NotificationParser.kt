package id.kalupi.domain.capture

interface NotificationParser {
    val packages: Set<String>
    fun parse(title: String, text: String): ParsedNotification?
}
