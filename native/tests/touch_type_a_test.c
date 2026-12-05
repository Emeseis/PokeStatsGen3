#include <assert.h>
#include "../touch_type_a.h"

static bool event(TouchTypeA *state, unsigned type, unsigned code, int value) {
    struct input_event ev = { .type = type, .code = code, .value = value };
    return touch_type_a_event(state, &ev);
}

static void contact(TouchTypeA *state, int id, int x, int y) {
    assert(!event(state, EV_ABS, ABS_MT_POSITION_X, x));
    assert(!event(state, EV_ABS, ABS_MT_POSITION_Y, y));
    assert(!event(state, EV_ABS, ABS_MT_TRACKING_ID, id));
    assert(!event(state, EV_SYN, SYN_MT_REPORT, 0));
}

int main(void) {
    TouchTypeA state = {0};
    assert(!event(&state, EV_KEY, BTN_TOUCH, 1));
    contact(&state, 3, 120, 242);
    assert(!event(&state, EV_SYN, SYN_REPORT, 0));
    // No negative tracking ID when the last Protocol A contact disappears.
    assert(!event(&state, EV_KEY, BTN_TOUCH, 0));
    assert(!event(&state, EV_SYN, SYN_MT_REPORT, 0));
    assert(event(&state, EV_SYN, SYN_REPORT, 0));
    assert(state.x == 120 && state.y == 242);
    assert(!event(&state, EV_SYN, SYN_REPORT, 0));

    assert(!event(&state, EV_KEY, BTN_TOUCH, 1));
    contact(&state, 0, 10, 20);
    contact(&state, 1, 40, 50);
    assert(!event(&state, EV_SYN, SYN_REPORT, 0));
    assert(!event(&state, EV_KEY, BTN_TOUCH, 0));
    assert(!event(&state, EV_SYN, SYN_REPORT, 0));
    return 0;
}
