#ifndef POKESTATS_TOUCH_TYPE_A_H
#define POKESTATS_TOUCH_TYPE_A_H

#include <stdbool.h>
#include <linux/input.h>

typedef struct {
    bool touching;
    bool was_touching;
    bool cancelled;
    bool packet_has_contact;
    bool have_x;
    bool have_y;
    unsigned frame_contacts;
    int x;
    int y;
} TouchTypeA;

// Protocol A sends contact packets, with BTN_TOUCH marking the gesture lifetime.
static bool touch_type_a_event(TouchTypeA *state, const struct input_event *event) {
    if (event->type == EV_KEY && event->code == BTN_TOUCH) {
        state->touching = event->value != 0;
    } else if (event->type == EV_ABS) {
        if (event->code == ABS_MT_TRACKING_ID && event->value >= 0) {
            state->packet_has_contact = true;
        } else if (event->code == ABS_MT_POSITION_X || event->code == ABS_X) {
            state->x = event->value;
            state->have_x = true;
            state->packet_has_contact = true;
        } else if (event->code == ABS_MT_POSITION_Y || event->code == ABS_Y) {
            state->y = event->value;
            state->have_y = true;
            state->packet_has_contact = true;
        }
    } else if (event->type == EV_SYN && event->code == SYN_MT_REPORT) {
        state->frame_contacts += state->packet_has_contact;
        state->packet_has_contact = false;
    } else if (event->type == EV_SYN && event->code == SYN_REPORT) {
        state->cancelled |= state->frame_contacts + state->packet_has_contact > 1;
        bool tap = state->was_touching && !state->touching &&
                   !state->cancelled && state->have_x && state->have_y;
        state->was_touching = state->touching;
        state->frame_contacts = 0;
        state->packet_has_contact = false;
        if (!state->touching) {
            state->cancelled = false;
            state->have_x = false;
            state->have_y = false;
        }
        return tap;
    }
    return false;
}

#endif
