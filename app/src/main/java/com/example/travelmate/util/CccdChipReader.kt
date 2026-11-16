package com.example.travelmate.util

import android.nfc.tech.IsoDep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jmrtd.BACKey
import org.jmrtd.PassportService
import org.jmrtd.lds.icao.DG1File
import net.sf.scuba.smartcards.CardService

data class CccdChipResult(
    val docNumber: String,
    val fullName: String,
    val dob: String,
    val gender: String
)

object CccdChipReader {

    suspend fun readCccdChip(
        isoDep: IsoDep,
        parsedQr: ParsedCccdData
    ): Result<CccdChipResult> = withContext(Dispatchers.IO) {
        try {
            if (!isoDep.isConnected) {
                isoDep.connect()
            }
            isoDep.timeout = 10000

            val cardService = CardService.getInstance(isoDep)
            val passportService = PassportService(
                cardService,
                256,
                224,
                false,
                false
            )

            passportService.open()

            val primaryBacKey = BACKey(parsedQr.docNumber, parsedQr.dobYyMmDd, parsedQr.expiryYyMmDd)
            val candidateBacKeys = listOf(
                primaryBacKey,
                BACKey(parsedQr.docNumber, parsedQr.dobYyMmDd, "991231"),
                BACKey(parsedQr.docNumber, parsedQr.dobYyMmDd, CccdUtils.adjustYearInExpiry(parsedQr.expiryYyMmDd, 1)),
                BACKey(parsedQr.docNumber, parsedQr.dobYyMmDd, CccdUtils.adjustYearInExpiry(parsedQr.expiryYyMmDd, -1))
            ).distinctBy { it.dateOfExpiry }

            var bacSuccess = false

            for (bacKey in candidateBacKeys) {
                try {
                    passportService.sendSelectApplet(false)
                    passportService.doBAC(bacKey)
                    bacSuccess = true
                    break
                } catch (bacErr: Exception) {
                    android.util.Log.w("CccdChipReader", "BAC attempt failed", bacErr)
                }
            }

            if (!bacSuccess) {
                return@withContext Result.failure(Exception("Sai khóa xác thực BAC. Vui lòng kiểm tra lại mã QR."))
            }

            // DG1 is required. BAC alone only opens the chip; compare its immutable
            // document number and date of birth with the QR before accepting data.
            val (chipDocNumber, chipDobYyMmDd) = try {
                val dg1InputStream = passportService.getInputStream(PassportService.EF_DG1)
                val dg1File = DG1File(dg1InputStream)
                val mrzInfo = dg1File.mrzInfo
                val documentNumber = mrzInfo.documentNumber.replace("<", "").trim()
                val dateOfBirth = mrzInfo.dateOfBirth
                Pair(documentNumber, dateOfBirth)
            } catch (e: Exception) {
                return@withContext Result.failure(Exception("Khong the doc du lieu chip CCCD", e))
            }

            if (chipDocNumber != parsedQr.docNumber || chipDobYyMmDd != parsedQr.dobYyMmDd) {
                return@withContext Result.failure(Exception("Du lieu QR khong khop voi chip CCCD"))
            }

            val result = CccdChipResult(
                docNumber = chipDocNumber,
                fullName = parsedQr.fullName,
                dob = parsedQr.dobDdMmYyyy,
                gender = parsedQr.gender
            )

            Result.success(result)
        } catch (e: Exception) {
            android.util.Log.e("CccdChipReader", "Fatal error reading CCCD Chip", e)
            Result.failure(e)
        } finally {
            runCatching { isoDep.close() }
        }
    }

}
