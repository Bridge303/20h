package Email

// Everything that sends an email goes through this, so the real email service can be added in one place.
interface EmailSender {
    fun send(to: String, subject: String, text: String)
}

// ONLY for your own computer: prints the email instead of sending it.
// Never use this on a real server, because the reset codes would end up in the logs.
object ConsoleEmailSender : EmailSender {
    override fun send(to: String, subject: String, text: String) {
        println("----- EMAIL to $to -----\n$subject\n\n$text\n-------------------------")
    }
}

// TODO before real users: replace ConsoleEmailSender with a real email service
@Volatile
var emailSender: EmailSender = ConsoleEmailSender
