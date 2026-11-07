package com.sosapppro.chat

/** Custody counts are for one carrier; never add incomplete copies on different devices. */
data class DeliveryProgress(val id: String, val keyExpiresAt: Long?, val complete: Boolean?,
    val expiresAt: Long?, val preparedFrames: Int, val carrierFrames: Int)

internal fun deliveryLabel(message: DirectMessage, progress: DeliveryProgress?, running: Boolean,
    connected: Boolean, now: Long): String = when {
    message.readAt > 0 -> "อ่านแล้ว"
    message.delivered -> "อุปกรณ์ผู้รับบันทึกแล้ว"
    !running -> "บันทึกแล้ว • เปิดเครือข่ายใกล้ตัวเพื่อส่งต่อ"
    connected -> "เชื่อมต่อผู้รับแล้ว • รอผู้รับยืนยันการบันทึก"
    progress?.expiresAt?.let { it <= now } == true -> "ข้อมูลส่งต่อหมดอายุ • รอเตรียมส่งใหม่"
    progress?.complete == true && progress.preparedFrames > 0 && progress.carrierFrames >= progress.preparedFrames ->
        if (message.media() != null) "ตัวกลางรับไฟล์ครบแล้ว • รอผู้รับยืนยันกลับมา"
        else "ฝากตัวกลางแล้ว • รอผู้รับยืนยันกลับมา"
    progress?.complete == true && progress.preparedFrames > 0 ->
        if (progress.carrierFrames > 0) "ตัวกลางรับแล้ว ${progress.carrierFrames}/${progress.preparedFrames} ส่วน • ยังรับไม่ครบ"
        else "พร้อมส่งผ่านตัวกลาง • รอเส้นทางถึงผู้รับ"
    progress?.keyExpiresAt?.let { it > now } != true -> "รอกุญแจผู้รับ • เปิดเครือข่ายเพื่อแลกข้อมูลผ่านตัวกลาง"
    message.media() != null -> "กำลังเตรียมไฟล์ส่งต่อ • ตัวกลางยังรับไม่ครบ"
    else -> "บันทึกแล้ว • รอเตรียมส่งผ่านเครือข่าย"
}
