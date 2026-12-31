#!/bin/sh
# Makes the camera sound of the screenshot popup out of noise and tones, so it is entirely our own. Needs sox.
# tools/shutter_sound.sh common/src/main/resources/assets/pneumono/sounds/screenshot.ogg
set -e
t=$(mktemp -d)
n="sox -R -n -r 44100 -c 1 -b 16"
# The mirror goes up, the curtain opens, and the curtain closes.
$n "$t/a.wav" synth 0.045 whitenoise highpass 1500 lowpass 7500 fade l 0.001 0.045 0.040 gain -9
$n "$t/b.wav" synth 0.030 sine 1900-900 fade l 0.001 0.030 0.026 gain -15
$n "$t/c.wav" synth 0.060 whitenoise highpass 900 lowpass 5200 fade l 0.001 0.060 0.055 gain -6
$n "$t/d.wav" synth 0.050 sine 420-180 fade l 0.001 0.050 0.045 gain -10
sox -R -m "$t/a.wav" "$t/b.wav" "|sox -R $t/c.wav -p pad 0.075" "|sox -R $t/d.wav -p pad 0.075" -c 1 "$t/all.wav" pad 0 0.04 reverb 12 60 20 gain -n -3
sox -R "$t/all.wav" -C 5 "$1"
rm -r "$t"
