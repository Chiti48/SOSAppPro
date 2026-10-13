package com.sosapppro.chat

import java.util.Locale

/** Keep the existing unguessable UUID invitations; tolerate formatted/copied invitation text. */
fun parseChatInvite(input: String): String {
    val normalized = input.trim().lowercase(Locale.ROOT)
        .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
    val matches = Regex("(?<![0-9a-f])[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(?![0-9a-f])")
        .findAll(normalized).map { it.value }.toList()
    require(matches.size == 1) { "กรุณาวางรหัสเชิญหรือข้อความเชิญที่มีรหัสห้องเดียว" }
    return matches.single()
}
