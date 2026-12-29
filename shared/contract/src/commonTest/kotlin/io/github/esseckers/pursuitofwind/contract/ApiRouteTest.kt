package io.github.esseckers.pursuitofwind.contract

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApiRouteTest {
    @Test
    fun `operation ids are the camel case of the route names`() {
        assertEquals("signInAnonymously", ApiRoute.SIGN_IN_ANONYMOUSLY.operationId)
        assertEquals("getSpotForecast", ApiRoute.GET_SPOT_FORECAST.operationId)
    }

    @Test
    fun `path parameters are filled in order`() {
        assertEquals(listOf("spotId"), ApiRoute.GET_SPOT_FORECAST.pathParameters)
        assertEquals("/v1/spots/spt_0001/forecast", ApiRoute.GET_SPOT_FORECAST.pathWith("spt_0001"))
        assertEquals("/v1/me/profile", ApiRoute.GET_PROFILE.pathWith())
        assertEquals("/v1/me", ApiRoute.DELETE_ACCOUNT.pathWith())
        assertEquals("deleteAccount", ApiRoute.DELETE_ACCOUNT.operationId)
        assertFailsWith<IllegalArgumentException> { ApiRoute.GET_SPOT_FORECAST.pathWith() }
    }

    @Test
    fun `every parameter is a whole path segment`() {
        ApiRoute.entries.forEach { route ->
            assertEquals(route.path.count { it == '{' }, route.pathParameters.size, route.name)
            assertEquals(route.path.count { it == '}' }, route.pathParameters.size, route.name)
        }
        assertEquals("/v1/spots/spt_1", ApiRoute.UPDATE_SPOT.pathWith("spt_1"))
    }

    @Test
    fun `only the token endpoints work without a token`() {
        assertFalse(ApiRoute.REFRESH_TOKENS.requiresAuth)
        assertTrue(ApiRoute.entries.filter { it.requiresAuth }.size == ApiRoute.entries.size - 2)
    }
}
