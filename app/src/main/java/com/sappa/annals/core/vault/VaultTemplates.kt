package com.sappa.annals.core.vault

/** Ready-made layouts so a new bank, card or login takes seconds to fill in. */
object VaultTemplates {
    data class F(val label: String, val kind: FieldKind = FieldKind.guess(label))
    data class Section(val name: String, val icon: String, val fields: List<F>)
    data class Template(val key: String, val title: String, val icon: String, val color: Long, val hint: String, val sections: List<Section>)

    val savings = Section("Savings account", "bank", listOf(F("Account holder"), F("Account number", FieldKind.NUMBER), F("IFSC code", FieldKind.TEXT), F("Branch"), F("Customer ID", FieldKind.TEXT)))
    val netBanking = Section("Net banking", "login", listOf(F("User ID", FieldKind.TEXT), F("Login password"), F("Transaction password"), F("Website", FieldKind.URL)))
    val mobileBanking = Section("Mobile banking", "phone", listOf(F("Registered mobile", FieldKind.PHONE), F("MPIN", FieldKind.SECRET), F("UPI ID", FieldKind.TEXT), F("UPI PIN", FieldKind.SECRET)))
    fun card(name: String) = Section(name, "card", listOf(F("Name on card"), F("Card number", FieldKind.CARD), F("Expiry (MM/YY)", FieldKind.DATE), F("CVV", FieldKind.SECRET), F("ATM PIN", FieldKind.SECRET)))
    val login = Section("Login", "login", listOf(F("Username", FieldKind.TEXT), F("Password", FieldKind.SECRET), F("Website", FieldKind.URL)))

    val all = listOf(
        Template("bank", "Bank", "bank", 0xFF1F4E79, "Accounts, cards, net banking", listOf(savings, netBanking, card("Debit card"), card("Credit card"), mobileBanking)),
        Template("card", "Card", "card", 0xFF6A1B9A, "Debit, credit or prepaid card", listOf(card("Card"), Section("Customer care", "phone", listOf(F("Helpline", FieldKind.PHONE), F("Card portal", FieldKind.URL))))),
        Template("login", "Website / app login", "login", 0xFF00695C, "Username, password, recovery", listOf(login, Section("Recovery", "shield", listOf(F("Recovery email", FieldKind.EMAIL), F("Recovery phone", FieldKind.PHONE), F("Backup codes", FieldKind.SECRET))))),
        Template("email", "Email account", "email", 0xFFC62828, "Address, password, app passwords", listOf(Section("Account", "email", listOf(F("Email address", FieldKind.EMAIL), F("Password", FieldKind.SECRET), F("Recovery phone", FieldKind.PHONE), F("App password", FieldKind.SECRET))))),
        Template("wifi", "Wi-Fi", "wifi", 0xFF0277BD, "Network name and password", listOf(Section("Network", "wifi", listOf(F("Network name (SSID)", FieldKind.TEXT), F("Password", FieldKind.SECRET), F("Security", FieldKind.TEXT))), Section("Router", "home", listOf(F("Admin URL", FieldKind.URL), F("Admin user", FieldKind.TEXT), F("Admin password", FieldKind.SECRET))))),
        Template("insurance", "Insurance", "shield", 0xFF2E7D32, "Policy, agent, renewal", listOf(Section("Policy", "shield", listOf(F("Policy number", FieldKind.NUMBER), F("Insurer"), F("Sum assured", FieldKind.NUMBER), F("Renewal date", FieldKind.DATE), F("Nominee"))), Section("Online access", "login", listOf(F("User ID", FieldKind.TEXT), F("Password", FieldKind.SECRET), F("Website", FieldKind.URL))))),
        Template("id", "Government ID", "id", 0xFFEF6C00, "Aadhaar, PAN, passport, licence", listOf(Section("Document", "id", listOf(F("Document type"), F("Number", FieldKind.NUMBER), F("Name as printed"), F("Issue date", FieldKind.DATE), F("Expiry date", FieldKind.DATE))))),
        Template("custom", "Blank", "folder", 0xFF455A64, "Start empty and add your own", emptyList()),
    )

    /** Sub-groups that can be added to any group. */
    val sectionPresets: List<Section> = listOf(savings, netBanking, mobileBanking, card("Debit card"), card("Credit card"), login,
        Section("Current account", "bank", savings.fields), Section("Fixed deposit", "bank", listOf(F("FD number", FieldKind.NUMBER), F("Amount", FieldKind.NUMBER), F("Maturity date", FieldKind.DATE))),
        Section("Locker", "shield", listOf(F("Locker number", FieldKind.NUMBER), F("Key number", FieldKind.TEXT))),
        Section("Notes", "note", listOf(F("Note", FieldKind.NOTE))))

    /** Label suggestions offered while adding a field. */
    val labelSuggestions = listOf(
        "Username", "Password", "PIN", "Account number", "IFSC code", "Customer ID", "Card number", "Expiry (MM/YY)", "CVV",
        "UPI ID", "UPI PIN", "MPIN", "Transaction password", "Email address", "Registered mobile", "Website", "Security question",
        "Security answer", "Policy number", "Note",
    )
}
