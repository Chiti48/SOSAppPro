# ผลการรัน Unit Test รายเคส

เวลารวบรวมรายงาน: 2026-10-26 01:18:06 (Asia/Bangkok)

Total: 20 | Passed: 20 | Failed: 0 | Skipped: 0

ผลด้านล่างอ่านจาก JUnit XML จริง รายละเอียดข้อมูลทดสอบและ assertion อยู่ใน TEST-CODE.md

| เคส | คลาส / เมธอด | สิ่งที่ตรวจสอบ / ผลที่คาดหวัง | ผลจริง | เวลา (วินาที) |
|---|---|---|---|---|
| TC-01 | com.sosapppro.ConnectionRecoveryTest.successResetsBackoffAndPeersAreIndependent | เชื่อมต่อสำเร็จแล้วรีเซ็ตเวลารอ และสถานะของแต่ละ peer ไม่รบกวนกัน | PASS | 0.018 |
| TC-02 | com.sosapppro.ConnectionRecoveryTest.repeatedIncomingCallbacksDoNotExtendDeadline | callback ซ้ำไม่เลื่อนเวลา timeout และ forget ล้างสถานะได้ | PASS | 0.001 |
| TC-03 | com.sosapppro.ConnectionRecoveryTest.missingCallbackTimesOutAndRetriesWithBoundedBackoff | ไม่มี callback ต้อง timeout ที่ 30 วินาที และรอ retry ตามช่วงเวลาที่กำหนด | PASS | 0.001 |
| TC-04 | com.sosapppro.domain.ChatInvitesTest.acceptsCodesAndSharedTextWithoutTruncating | รับ UUID ตัวพิมพ์ใหญ่ ข้อความแชร์ deep link และอักขระแฝงได้เป็นรหัสเดียวกัน | PASS | 0.036 |
| TC-05 | com.sosapppro.domain.ChatInvitesTest.refusesAmbiguousOrInvalidInvitations | ปฏิเสธรหัสว่าง ไม่ครบ ผิดรูปแบบ หรือมีหลายรหัส | PASS | 0.024 |
| TC-06 | com.sosapppro.domain.LocationPointTest.latePacketsCannotReviveStoppedShareAndDifferentSendersStaySeparate | แพ็กเก็ตเก่าไม่ทำให้การแชร์ที่หยุดแล้วกลับมา และแยกตำแหน่งตามผู้ส่ง | PASS | 0.054 |
| TC-07 | com.sosapppro.domain.LocationPointTest.payloadValidationFreshnessAndLegacyLinks | ตำแหน่ง encode/decode ได้ ตรวจความสดใหม่ ค่าผิดรูปแบบ และลิงก์ตำแหน่งเดิม | PASS | 0.004 |
| TC-08 | com.sosapppro.domain.ProtocolTest.signedPayloadSurvivesWireRoundTripAndRejectsTampering | ลายเซ็น SOS ยังตรวจสอบผ่านหลังแปลงข้อมูล และปฏิเสธข้อความหรือผู้ส่งที่ถูกแก้ไข | PASS | 0.104 |
| TC-09 | com.sosapppro.domain.ProtocolTest.rejectInvalidCoordinatesAndUnboundedTtl | ปฏิเสธพิกัดผิดหรือไม่ครบ อายุข้อความเกินขอบเขต และข้อความเกิน 240 ตัวอักษร | PASS | 0.007 |
| TC-10 | com.sosapppro.domain.ProtocolTest.duplicateOldRevisionAndOriginTakeoverAreRejected | ปฏิเสธ revision ซ้ำ เก่า และการเปลี่ยนเจ้าของ รับ revision ใหม่ที่ถูกต้อง | PASS | 0.002 |
| TC-11 | com.sosapppro.domain.ProtocolTest.cancellationAndDeletionAreMonotonic | คำขอที่ยกเลิกหรือลบแล้วไม่กลับมา active หรือยกเลิกการลบด้วย revision ใหม่ | PASS | 0.001 |
| TC-12 | com.sosapppro.domain.ProtocolTest.retentionNeverDeletesActiveOrUnsyncedRecords | ไม่ล้างคำขอ active หรือยังไม่ซิงก์ และล้างรายการที่เข้าเงื่อนไขได้ | PASS | 0.001 |
| TC-13 | com.sosapppro.ui.RescueModelsTest.distanceRequiresRecentOwnFixAndCoordinates | ระยะทางจุดเดียวกันเท่ากับ 0 และต่างละติจูด 1 องศาประมาณ 111.195 กม.; พิกัดเก่าหรือไม่ครบคืน null | PASS | 0.002 |
| TC-14 | com.sosapppro.ui.RescueModelsTest.assignedWorkStaysFindableAfterRequestExpires | งานที่ช่วยอยู่หรือเสร็จแล้วค้นพบในตัวกรองที่เหมาะสมแม้คำขอหมดอายุ | PASS | 0.002 |
| TC-15 | com.sosapppro.ui.RescueModelsTest.waitingExcludesExpiredClosedOwnedAndDeletedRequests | รายการงานใหม่ไม่รวมคำขอหมดอายุ ปิดแล้ว ของตัวเอง ลบแล้ว หรือรับงานแล้ว | PASS | 0.0 |
| TC-16 | com.sosapppro.ui.SosStatusTest.closedAndDeletedRequestsNeverAppearCurrentEvenAfterExpiry | คำขอปิดหรือลบแสดง CLOSED และไม่เป็นคำขอปัจจุบันทั้งก่อนและหลังหมดอายุ | PASS | 0.003 |
| TC-17 | com.sosapppro.ui.SosStatusTest.disconnectKeepsRequestButDoesNotClaimCurrentStatus | หลุดการเชื่อมต่อแสดง UNCONFIRMED โดยยังเก็บคำขอ และกลับมา ACTIVE เมื่อเชื่อมต่อ | PASS | 0.002 |
| TC-18 | com.sosapppro.ui.SosStatusTest.ownedRequestStaysOpenOfflineAndCanBeRenewedAfterExpiry | คำขอของตัวเองยัง ACTIVE ขณะออฟไลน์ และต่ออายุหลังหมดอายุได้ | PASS | 0.0 |
| TC-19 | com.sosapppro.ui.SosStatusTest.expiryOverridesConnectionAndActiveFlagAtExactBoundary | เมื่อถึง expiresAt พอดีต้อง EXPIRED และไม่เป็นคำขอปัจจุบัน แม้ยังเชื่อมต่อ | PASS | 0.0 |
| TC-20 | com.sosapppro.ui.SosStatusTest.freshRevisionCanReplaceExpiredStatusWithoutDeletingHistory | revision ใหม่ที่ต่ออายุเปลี่ยนคำขอหมดอายุเป็นสถานะตามการเชื่อมต่อได้ | PASS | 0.0 |

## คำสั่งรันแต่ละเคส

รันจากโฟลเดอร์โปรเจกต์ เลือกคำสั่งของเคสที่ต้องการ การรันเฉพาะเคสจะสร้างรายงาน Gradle รอบใหม่ซึ่งมีเฉพาะเคสนั้น

### TC-01: successResetsBackoffAndPeersAreIndependent

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ConnectionRecoveryTest.successResetsBackoffAndPeersAreIndependent' --rerun-tasks --console=plain
```

### TC-02: repeatedIncomingCallbacksDoNotExtendDeadline

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ConnectionRecoveryTest.repeatedIncomingCallbacksDoNotExtendDeadline' --rerun-tasks --console=plain
```

### TC-03: missingCallbackTimesOutAndRetriesWithBoundedBackoff

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ConnectionRecoveryTest.missingCallbackTimesOutAndRetriesWithBoundedBackoff' --rerun-tasks --console=plain
```

### TC-04: acceptsCodesAndSharedTextWithoutTruncating

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.domain.ChatInvitesTest.acceptsCodesAndSharedTextWithoutTruncating' --rerun-tasks --console=plain
```

### TC-05: refusesAmbiguousOrInvalidInvitations

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.domain.ChatInvitesTest.refusesAmbiguousOrInvalidInvitations' --rerun-tasks --console=plain
```

### TC-06: latePacketsCannotReviveStoppedShareAndDifferentSendersStaySeparate

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.domain.LocationPointTest.latePacketsCannotReviveStoppedShareAndDifferentSendersStaySeparate' --rerun-tasks --console=plain
```

### TC-07: payloadValidationFreshnessAndLegacyLinks

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.domain.LocationPointTest.payloadValidationFreshnessAndLegacyLinks' --rerun-tasks --console=plain
```

### TC-08: signedPayloadSurvivesWireRoundTripAndRejectsTampering

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.domain.ProtocolTest.signedPayloadSurvivesWireRoundTripAndRejectsTampering' --rerun-tasks --console=plain
```

### TC-09: rejectInvalidCoordinatesAndUnboundedTtl

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.domain.ProtocolTest.rejectInvalidCoordinatesAndUnboundedTtl' --rerun-tasks --console=plain
```

### TC-10: duplicateOldRevisionAndOriginTakeoverAreRejected

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.domain.ProtocolTest.duplicateOldRevisionAndOriginTakeoverAreRejected' --rerun-tasks --console=plain
```

### TC-11: cancellationAndDeletionAreMonotonic

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.domain.ProtocolTest.cancellationAndDeletionAreMonotonic' --rerun-tasks --console=plain
```

### TC-12: retentionNeverDeletesActiveOrUnsyncedRecords

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.domain.ProtocolTest.retentionNeverDeletesActiveOrUnsyncedRecords' --rerun-tasks --console=plain
```

### TC-13: distanceRequiresRecentOwnFixAndCoordinates

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ui.RescueModelsTest.distanceRequiresRecentOwnFixAndCoordinates' --rerun-tasks --console=plain
```

### TC-14: assignedWorkStaysFindableAfterRequestExpires

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ui.RescueModelsTest.assignedWorkStaysFindableAfterRequestExpires' --rerun-tasks --console=plain
```

### TC-15: waitingExcludesExpiredClosedOwnedAndDeletedRequests

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ui.RescueModelsTest.waitingExcludesExpiredClosedOwnedAndDeletedRequests' --rerun-tasks --console=plain
```

### TC-16: closedAndDeletedRequestsNeverAppearCurrentEvenAfterExpiry

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ui.SosStatusTest.closedAndDeletedRequestsNeverAppearCurrentEvenAfterExpiry' --rerun-tasks --console=plain
```

### TC-17: disconnectKeepsRequestButDoesNotClaimCurrentStatus

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ui.SosStatusTest.disconnectKeepsRequestButDoesNotClaimCurrentStatus' --rerun-tasks --console=plain
```

### TC-18: ownedRequestStaysOpenOfflineAndCanBeRenewedAfterExpiry

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ui.SosStatusTest.ownedRequestStaysOpenOfflineAndCanBeRenewedAfterExpiry' --rerun-tasks --console=plain
```

### TC-19: expiryOverridesConnectionAndActiveFlagAtExactBoundary

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ui.SosStatusTest.expiryOverridesConnectionAndActiveFlagAtExactBoundary' --rerun-tasks --console=plain
```

### TC-20: freshRevisionCanReplaceExpiredStatusWithoutDeletingHistory

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\gradlew.ps1 :app:testOfflineDebugUnitTest --tests 'com.sosapppro.ui.SosStatusTest.freshRevisionCanReplaceExpiredStatusWithoutDeletingHistory' --rerun-tasks --console=plain
```

