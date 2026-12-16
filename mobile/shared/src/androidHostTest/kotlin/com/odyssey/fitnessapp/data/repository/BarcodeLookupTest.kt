package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.remote.ApiJson
import com.odyssey.fitnessapp.data.remote.BarcodeLookupDto
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.remote.FoodDto
import com.odyssey.fitnessapp.domain.Nutrients
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BarcodeLookupTest {
    private var driver: JdbcSqliteDriver? = null
    private var answer: Any = HttpStatusCode.ServiceUnavailable
    private val asked = mutableListOf<String>()

    @AfterTest
    fun close() {
        driver?.close()
    }

    private fun repository(io: kotlinx.coroutines.CoroutineDispatcher): FoodRepository {
        val (d, database) = inMemoryDatabase(io)
        driver = d
        val api = FitnessApi("http://test", tokenProvider = { "token" }, engine = MockEngine { request ->
            asked += request.url.encodedPath
            when (val a = answer) {
                is BarcodeLookupDto -> respond(ApiJson.encodeToString(a), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                is HttpStatusCode -> respondError(a)
                is Throwable -> throw a
                else -> error("unexpected answer")
            }
        })
        return FoodRepository(database, api)
    }

    private val milk = FoodDto(
        id = "0f8fad5b-d9cb-469f-a165-70867728950e", source = "off", barcode = "5941234567890", name = "Lapte 1,5%",
        brand = "Zuzu", kcalPer100g = 46.0, proteinPer100g = 3.2, carbsPer100g = 4.7, fatPer100g = 1.5,
        servingGrams = 250.0, servingLabel = "1 pahar",
    )

    @Test
    fun aFoundProductIsKeptAndThenFoundOfflineUnderEitherBarcodeForm() = runTest {
        val foods = repository(UnconfinedTestDispatcher(testScheduler))
        answer = BarcodeLookupDto("found", milk)

        val found = foods.lookupBarcode(" 5941234567890 ")
        assertEquals(
            FoodItem(milk.id, false, "Lapte 1,5%", "Zuzu", Nutrients(46_00, 3_20, 4_70, 1_50), 250_00, "1 pahar", "5941234567890"),
            (found as BarcodeOutcome.Found).food,
        )
        assertEquals(listOf("/api/foods/barcode/5941234567890"), asked)

        // Offline now: the phone answers from what it kept.
        answer = java.io.IOException("offline")
        assertEquals(found, foods.lookupBarcode("5941234567890"))
        assertEquals(1, asked.size)

        // A UPC-A (12 digits) read by the scanner is the same product as its EAN-13 with a leading zero.
        answer = BarcodeLookupDto("found", milk.copy(barcode = "0123456789012"))
        foods.lookupBarcode("0123456789012")
        assertEquals("0123456789012", (foods.lookupBarcode("123456789012") as BarcodeOutcome.Found).food.barcode)
        assertEquals(2, asked.size)
    }

    @Test
    fun unknownIncompleteOfflineAndFailingLookupsSayWhatToDo() = runTest {
        val foods = repository(UnconfinedTestDispatcher(testScheduler))
        answer = BarcodeLookupDto("not_found")
        assertEquals(BarcodeOutcome.NotFound, foods.lookupBarcode("5940000000001"))
        answer = BarcodeLookupDto("incomplete", name = "Napolitane", brand = "Joe")
        assertEquals(BarcodeOutcome.Incomplete("Napolitane", "Joe"), foods.lookupBarcode("5940000000002"))
        answer = java.io.IOException("offline")
        assertEquals(BarcodeOutcome.Offline, foods.lookupBarcode("5940000000003"))
        answer = HttpStatusCode.ServiceUnavailable
        assertEquals(BarcodeOutcome.Unavailable, foods.lookupBarcode("5940000000004"))
        answer = HttpStatusCode.Unauthorized
        assertFailsWith<ApiException.Unauthorized> { foods.lookupBarcode("5940000000005") }

        // Not a barcode: never sent.
        val before = asked.size
        assertEquals(BarcodeOutcome.NotFound, foods.lookupBarcode("12345"))
        assertEquals(BarcodeOutcome.NotFound, foods.lookupBarcode("59400000000x1"))
        assertEquals(before, asked.size)
    }

    @Test
    fun barcodeShapes() {
        assertTrue(isBarcode("12345678"))
        assertTrue(isBarcode("123456789012"))
        assertTrue(isBarcode("1234567890123"))
        assertTrue(isBarcode("12345678901234"))
        assertFalse(isBarcode("1234567"))
        assertFalse(isBarcode("1234567890"))
        assertFalse(isBarcode("123456789012345"))
        assertFalse(isBarcode("1234567a"))
        assertEquals(listOf("123456789012", "0123456789012"), barcodeVariants("123456789012"))
        assertEquals(listOf("0123456789012", "123456789012"), barcodeVariants("0123456789012"))
        assertEquals(listOf("5941234567890"), barcodeVariants("5941234567890"))
    }
}
