package top.shotaro.keel.domain.mail

enum class MailFolderRole(val displayName: String) {
    INBOX("受信トレイ"),
    SENT("送信済み"),
    ARCHIVE("アーカイブ"),
    SPAM("迷惑メール"),
    TRASH("ゴミ箱"),
    DRAFTS("下書き"),
    ALL_MAIL("すべてのメール"),
    OTHER("その他"),
}

data class MailFolder(
    val name: String,
    val role: MailFolderRole,
    val selectable: Boolean = true,
)
