package com.zanda.copilot.data.local

object SeedData {

    fun getTemplates(): List<TemplateEntity> = listOf(
        // FIRST_REMIND
        TemplateEntity(
            id = "tpl_fr_01",
            category = "FIRST_REMIND",
            title = "Polite first reminder",
            bodyEn = "Dear {customer_name}, this is a friendly reminder from {company_name} regarding your payment of {amount} which was due on {due_date}. Please arrange payment at your earliest convenience. For any queries, feel free to respond to this message. Thank you. — {agent_name}",
            bodyUr = "Janab {customer_name}, ye {company_name} ki taraf se aik yaad dehani hai ke aap ki {amount} ki payment {due_date} ko wajib ul ada thi. Barae meherbani jald az jald payment ka intezam karein. Kisi bhi sawal ke liye is message ka jawab dein. Shukriya. — {agent_name}",
            variables = "[\"customer_name\",\"company_name\",\"amount\",\"due_date\",\"agent_name\"]",
            sortOrder = 1
        ),
        TemplateEntity(
            id = "tpl_fr_02",
            category = "FIRST_REMIND",
            title = "Short reminder",
            bodyEn = "Hi {customer_name}, a quick reminder that your payment of {amount} was due on {due_date}. Please arrange at your convenience. — {agent_name}, {company_name}",
            bodyUr = "Assalam o Alaikum {customer_name}, aap ki {amount} ki payment {due_date} ko due thi. Barae meherbani jald payment karein. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"amount\",\"due_date\",\"agent_name\",\"company_name\"]",
            sortOrder = 2
        ),

        // FOLLOW_UP
        TemplateEntity(
            id = "tpl_fu_01",
            category = "FOLLOW_UP",
            title = "Follow-up with overdue days",
            bodyEn = "Dear {customer_name}, we notice your payment of {amount} is now {days_overdue} days overdue (Ref: {reference_number}). Please arrange payment today to avoid further action. Reply here if you need to discuss a payment plan. — {agent_name}, {company_name}",
            bodyUr = "Janab {customer_name}, aap ki {amount} ki payment ab {days_overdue} din late hai (Ref: {reference_number}). Barae meherbani aaj hi payment ka intezam karein taa ke mazeed kaarwai se bacha ja sake. Payment plan ke liye yahan jawab dein. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"amount\",\"days_overdue\",\"reference_number\",\"agent_name\",\"company_name\"]",
            sortOrder = 1
        ),
        TemplateEntity(
            id = "tpl_fu_02",
            category = "FOLLOW_UP",
            title = "Gentle follow-up",
            bodyEn = "Hi {customer_name}, following up on our previous message. Your payment of {amount} is still pending. Please let us know when we can expect the payment. Ref: {reference_number}. — {agent_name}",
            bodyUr = "Janab {customer_name}, pichle message ke hawale se. Aap ki {amount} ki payment abhi tak pending hai. Barae meherbani bataein ke payment kab tak ho sakti hai. Ref: {reference_number}. — {agent_name}",
            variables = "[\"customer_name\",\"amount\",\"reference_number\",\"agent_name\"]",
            sortOrder = 2
        ),

        // OVERDUE_WARN
        TemplateEntity(
            id = "tpl_ow_01",
            category = "OVERDUE_WARN",
            title = "Formal overdue warning",
            bodyEn = "Dear {customer_name}, IMPORTANT: Your payment of {amount} is now {days_overdue} days overdue. This is a formal notice that failure to pay within 48 hours may result in additional charges and escalation to our legal department. Please contact us immediately. Ref: {reference_number}. — {agent_name}, {company_name}",
            bodyUr = "Janab {customer_name}, AHEM: Aap ki {amount} ki payment ab {days_overdue} din late hai. Ye rasmi notice hai ke 48 ghanton mein payment na hone ki surat mein izafi charges aur qanooni kaarwai ho sakti hai. Fori rabta karein. Ref: {reference_number}. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"amount\",\"days_overdue\",\"reference_number\",\"agent_name\",\"company_name\"]",
            sortOrder = 1
        ),
        TemplateEntity(
            id = "tpl_ow_02",
            category = "OVERDUE_WARN",
            title = "Overdue with balance",
            bodyEn = "Dear {customer_name}, your remaining balance of {remaining_balance} is now {days_overdue} days overdue. Immediate payment is required to avoid further action. Ref: {reference_number}. — {agent_name}, {company_name}",
            bodyUr = "Janab {customer_name}, aap ki baaqi raqam {remaining_balance} ab {days_overdue} din late hai. Fori payment zaroori hai. Ref: {reference_number}. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"remaining_balance\",\"days_overdue\",\"reference_number\",\"agent_name\",\"company_name\"]",
            sortOrder = 2
        ),

        // PAY_CONFIRM
        TemplateEntity(
            id = "tpl_pc_01",
            category = "PAY_CONFIRM",
            title = "Payment received confirmation",
            bodyEn = "Dear {customer_name}, we have received your payment of {amount} on {payment_date}. Thank you for your prompt payment. Your account is now up to date. Ref: {reference_number}. — {agent_name}, {company_name}",
            bodyUr = "Janab {customer_name}, aap ki {amount} ki payment {payment_date} ko moosool ho gayi. Aap ki baroqt payment ka shukriya. Aap ka account ab updated hai. Ref: {reference_number}. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"amount\",\"payment_date\",\"reference_number\",\"agent_name\",\"company_name\"]",
            sortOrder = 1
        ),
        TemplateEntity(
            id = "tpl_pc_02",
            category = "PAY_CONFIRM",
            title = "Short payment thanks",
            bodyEn = "Thank you {customer_name}! We have received your payment of {amount}. Your account is up to date. — {agent_name}",
            bodyUr = "Shukriya {customer_name}! Aap ki {amount} ki payment mil gayi hai. Aap ka account updated hai. — {agent_name}",
            variables = "[\"customer_name\",\"amount\",\"agent_name\"]",
            sortOrder = 2
        ),

        // PAY_PARTIAL
        TemplateEntity(
            id = "tpl_pp_01",
            category = "PAY_PARTIAL",
            title = "Partial payment acknowledgment",
            bodyEn = "Dear {customer_name}, we acknowledge your partial payment of {partial_amount} received on {payment_date}. Your remaining balance is {remaining_balance}. Please arrange to clear the balance at your earliest. Ref: {reference_number}. — {agent_name}, {company_name}",
            bodyUr = "Janab {customer_name}, aap ki {partial_amount} ki juzwi payment {payment_date} ko moosool hui. Baaqi raqam {remaining_balance} hai. Barae meherbani jald baaqi raqam ada karein. Ref: {reference_number}. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"partial_amount\",\"payment_date\",\"remaining_balance\",\"reference_number\",\"agent_name\",\"company_name\"]",
            sortOrder = 1
        ),
        TemplateEntity(
            id = "tpl_pp_02",
            category = "PAY_PARTIAL",
            title = "Partial with urgency",
            bodyEn = "Dear {customer_name}, thank you for your payment of {partial_amount}. However, {remaining_balance} is still outstanding and requires immediate attention. Please arrange payment soon. Ref: {reference_number}. — {agent_name}",
            bodyUr = "Janab {customer_name}, {partial_amount} ki payment ka shukriya. Lekin {remaining_balance} abhi baaqi hai aur fori tawajjo chahiye. Jald payment karein. Ref: {reference_number}. — {agent_name}",
            variables = "[\"customer_name\",\"partial_amount\",\"remaining_balance\",\"reference_number\",\"agent_name\"]",
            sortOrder = 2
        ),

        // ESCALATE
        TemplateEntity(
            id = "tpl_es_01",
            category = "ESCALATE",
            title = "Legal escalation warning",
            bodyEn = "Dear {customer_name}, despite multiple reminders, your overdue amount of {amount} remains unpaid ({days_overdue} days). We regret to inform you that your case will be escalated to our legal department within 24 hours if payment is not received. Please contact us urgently. Ref: {reference_number}. — {agent_name}, {company_name}",
            bodyUr = "Janab {customer_name}, kai martaba yaad dehani ke baad bhi aap ki {amount} ki raqam ({days_overdue} din) baqi hai. Hum afsos se bata rahe hain ke 24 ghanton mein payment na milne par aap ka case qanooni department ko bheja jayega. Fori rabta karein. Ref: {reference_number}. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"amount\",\"days_overdue\",\"reference_number\",\"agent_name\",\"company_name\"]",
            sortOrder = 1
        ),
        TemplateEntity(
            id = "tpl_es_02",
            category = "ESCALATE",
            title = "Final notice",
            bodyEn = "FINAL NOTICE: {customer_name}, this is our last attempt to resolve your overdue balance of {amount} before escalation. Please respond immediately or arrange payment. Ref: {reference_number}. — {agent_name}, {company_name}",
            bodyUr = "AAKHRI NOTICE: {customer_name}, ye escalation se pehle aap ki {amount} ki baaqi raqam ke hawale se hamari aakhri koshish hai. Fori jawab dein ya payment karein. Ref: {reference_number}. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"amount\",\"reference_number\",\"agent_name\",\"company_name\"]",
            sortOrder = 2
        ),

        // PTP
        TemplateEntity(
            id = "tpl_ptp_01",
            category = "PTP",
            title = "Promise to pay confirmation",
            bodyEn = "Dear {customer_name}, thank you for confirming your commitment to pay {amount} by {due_date}. We have noted this arrangement (Ref: {reference_number}). Please ensure timely payment to avoid any further action. — {agent_name}, {company_name}",
            bodyUr = "Janab {customer_name}, {due_date} tak {amount} ada karne ke waade ka shukriya. Ye intezam note kar liya gaya hai (Ref: {reference_number}). Barae meherbani waqt par payment karein. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"amount\",\"due_date\",\"reference_number\",\"agent_name\",\"company_name\"]",
            sortOrder = 1
        ),
        TemplateEntity(
            id = "tpl_ptp_02",
            category = "PTP",
            title = "PTP reminder",
            bodyEn = "Hi {customer_name}, a reminder that your promised payment of {amount} is due on {due_date}. Please ensure timely payment. Ref: {reference_number}. — {agent_name}",
            bodyUr = "Janab {customer_name}, yaad dehani ke aap ne {due_date} tak {amount} ki payment ka waada kiya tha. Barae meherbani waqt par payment karein. Ref: {reference_number}. — {agent_name}",
            variables = "[\"customer_name\",\"amount\",\"due_date\",\"reference_number\",\"agent_name\"]",
            sortOrder = 2
        ),

        // DISPUTE
        TemplateEntity(
            id = "tpl_dis_01",
            category = "DISPUTE",
            title = "Dispute acknowledgment",
            bodyEn = "Dear {customer_name}, we have noted your concern regarding your account (Ref: {reference_number}). Our team is reviewing your case and will get back to you within 48 hours. In the meantime, please share any supporting documents. — {agent_name}, {company_name}",
            bodyUr = "Janab {customer_name}, aap ke account (Ref: {reference_number}) ke hawale se aap ki tashweesh note kar li gayi hai. Hamari team 48 ghanton mein jawab degi. Is doran koi bhi saboot/documents share karein. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"reference_number\",\"agent_name\",\"company_name\"]",
            sortOrder = 1
        ),
        TemplateEntity(
            id = "tpl_dis_02",
            category = "DISPUTE",
            title = "Dispute resolution update",
            bodyEn = "Dear {customer_name}, we are still reviewing your dispute (Ref: {reference_number}). We appreciate your patience and will provide an update shortly. — {agent_name}, {company_name}",
            bodyUr = "Janab {customer_name}, aap ka dispute (Ref: {reference_number}) abhi review mein hai. Aap ke sabr ka shukriya, jald update denge. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"reference_number\",\"agent_name\",\"company_name\"]",
            sortOrder = 2
        ),

        // GENERAL
        TemplateEntity(
            id = "tpl_gen_01",
            category = "GENERAL",
            title = "Greeting",
            bodyEn = "Assalam o Alaikum {customer_name}, this is {agent_name} from {company_name}. How are you? I'm reaching out regarding your account.",
            bodyUr = "Assalam o Alaikum {customer_name}, main {agent_name} {company_name} se baat kar raha hoon. Kaise hain aap? Main aap ke account ke hawale se rabta kar raha hoon.",
            variables = "[\"customer_name\",\"agent_name\",\"company_name\"]",
            sortOrder = 1
        ),
        TemplateEntity(
            id = "tpl_gen_02",
            category = "GENERAL",
            title = "Closing",
            bodyEn = "Thank you for your time, {customer_name}. If you have any questions, please don't hesitate to reach out. Have a good day. — {agent_name}",
            bodyUr = "Aap ke waqt ka shukriya, {customer_name}. Koi sawal ho to befikr hoke poochein. Acha din guzarein. — {agent_name}",
            variables = "[\"customer_name\",\"agent_name\"]",
            sortOrder = 2
        ),
        TemplateEntity(
            id = "tpl_gen_03",
            category = "GENERAL",
            title = "Request callback",
            bodyEn = "Dear {customer_name}, could you please share a convenient time for a call? We'd like to discuss your account (Ref: {reference_number}). — {agent_name}, {company_name}",
            bodyUr = "Janab {customer_name}, kya aap call ke liye munasib waqt bata sakte hain? Hum aap ke account (Ref: {reference_number}) ke baare mein baat karna chahte hain. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"reference_number\",\"agent_name\",\"company_name\"]",
            sortOrder = 3
        ),
        TemplateEntity(
            id = "tpl_gen_04",
            category = "GENERAL",
            title = "Thank you",
            bodyEn = "Thank you for your cooperation, {customer_name}. We appreciate your promptness. — {agent_name}, {company_name}",
            bodyUr = "Aap ke taawun ka shukriya, {customer_name}. Hum aap ki baroqt kaarwai ki qadr karte hain. — {agent_name}, {company_name}",
            variables = "[\"customer_name\",\"agent_name\",\"company_name\"]",
            sortOrder = 4
        )
    )
}
