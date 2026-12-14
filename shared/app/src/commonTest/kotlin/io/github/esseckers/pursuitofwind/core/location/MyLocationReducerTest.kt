package io.github.esseckers.pursuitofwind.core.location

import io.github.esseckers.pursuitofwind.core.map.MyPositionUi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class MyLocationReducerTest {
    private fun fold(
        vararg results: MyLocationResult,
        from: MyLocationState = MyLocationState(),
    ): MyLocationState = results.fold(from) { state, result -> MyLocationReducer.reduce(state, result) }

    @Test
    fun `nothing shows or moves before anything happened`() {
        assertEquals(MyPositionUi(shown = false, centering = false), MyLocationState().position())
    }

    @Test
    fun `a map that opens with the position allowed shows the rider and goes to them`() {
        val state = fold(MyLocationResult.Asking, MyLocationResult.Opened(granted = true))

        assertEquals(MyLocationState(shown = true, centering = Centering.OPENED, opened = true), state)
        assertEquals(MyPositionUi(shown = true, centering = true), state.position())
    }

    @Test
    fun `a map that opens with the position refused stays as it is and says nothing`() {
        val state = fold(MyLocationResult.Asking, MyLocationResult.Opened(granted = false))

        assertEquals(MyLocationState(opened = true), state)
        assertEquals(MyPositionUi(), state.position())
    }

    @Test
    fun `the button answered yes shows the rider and goes to them`() {
        val state = fold(MyLocationResult.Asking, MyLocationResult.Answered(granted = true))

        assertEquals(MyLocationState(shown = true, centering = Centering.TAPPED), state)
        assertEquals(MyPositionUi(shown = true, centering = true, byRider = true), state.position())
    }

    @Test
    fun `the button answered no says the position is off for the app and moves nothing`() {
        val state = fold(MyLocationResult.Asking, MyLocationResult.Answered(granted = false))

        assertEquals(MyLocationState(notice = MyLocationNotice.PERMISSION_OFF), state)
        assertEquals(MyPositionUi(), state.position())
    }

    @Test
    fun `a new question clears the notice and a yes after a no takes it away`() {
        val refused = fold(MyLocationResult.Answered(granted = false))

        assertEquals(null, fold(MyLocationResult.Asking, from = refused).notice)
        assertEquals(null, fold(MyLocationResult.Answered(granted = true), from = refused).notice)
    }

    @Test
    fun `a tap while the map is still going to the rider on opening takes over the reason`() {
        val state = fold(MyLocationResult.Opened(granted = true), MyLocationResult.Answered(granted = true))

        assertEquals(Centering.TAPPED, state.centering)
    }

    @Test
    fun `a map that opens after a tap keeps the reason of the tap`() {
        val state = fold(MyLocationResult.Answered(granted = true), MyLocationResult.Opened(granted = true))

        assertEquals(Centering.TAPPED, state.centering)
    }

    @Test
    fun `the camera that went to the rider ends the request and says nothing`() {
        val state = fold(MyLocationResult.Answered(granted = true), MyLocationResult.Centered(found = true))

        assertEquals(MyLocationState(shown = true), state)
        assertFalse(state.position().centering)
    }

    @Test
    fun `no position after the button says so and the dot stays allowed`() {
        val state = fold(MyLocationResult.Answered(granted = true), MyLocationResult.Centered(found = false))

        assertEquals(MyLocationState(shown = true, notice = MyLocationNotice.NO_POSITION), state)
    }

    @Test
    fun `no position when the map opened says nothing`() {
        val state = fold(MyLocationResult.Opened(granted = true), MyLocationResult.Centered(found = false))

        assertEquals(MyLocationState(shown = true, opened = true), state)
    }

    @Test
    fun `a report with no request pending changes nothing`() {
        val state = fold(MyLocationResult.Centered(found = false), from = MyLocationState(shown = true))

        assertEquals(MyLocationState(shown = true), state)
    }

    @Test
    fun `a question cut short ends the asking and nothing else`() {
        val state = fold(MyLocationResult.Asking, MyLocationResult.Cancelled)

        assertEquals(MyLocationState(), state)
    }

    @Test
    fun `the notice goes when it is dismissed`() {
        val state = fold(MyLocationResult.NoticeDismissed, from = MyLocationState(notice = MyLocationNotice.NO_POSITION))

        assertEquals(null, state.notice)
    }

    @Test
    fun `coming back with the position allowed shows the rider clears the refusal and moves nothing`() {
        val state = fold(MyLocationResult.Rechecked(granted = true), from = MyLocationState(notice = MyLocationNotice.PERMISSION_OFF))

        assertEquals(MyLocationState(shown = true), state)
        assertEquals(MyPositionUi(shown = true, centering = false), state.position())
    }

    @Test
    fun `coming back with the position allowed keeps a notice about no position`() {
        val state = fold(MyLocationResult.Rechecked(granted = true), from = MyLocationState(notice = MyLocationNotice.NO_POSITION))

        assertEquals(MyLocationNotice.NO_POSITION, state.notice)
    }

    @Test
    fun `coming back with the position taken away hides the rider`() {
        val state = fold(MyLocationResult.Rechecked(granted = false), from = MyLocationState(shown = true, centering = Centering.OPENED))

        assertEquals(MyLocationState(), state)
    }

    @Test
    fun `coming back while a question is on screen changes nothing`() {
        val asking = MyLocationState(asking = true)

        assertEquals(asking, fold(MyLocationResult.Rechecked(granted = true), from = asking))
    }
}
