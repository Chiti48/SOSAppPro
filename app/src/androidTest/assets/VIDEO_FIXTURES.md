Synthetic test clips generated with FFmpeg lavfi testsrc2 (no user media).

- video-portrait.mp4: 4 seconds, H.264 1280x720 at 30 fps, 2.5 Mbps requested, rotation metadata 90 degrees; AAC stereo 440 Hz test tone.
- video-silent.mp4: the same synthetic pattern at 640x360, 900 kbps requested, no audio.
- video-tiny.mp4: 1 second, 160x90 at 12 fps, 40 kbps requested, no audio.

These verify actual Android transcoding, rotation, duration, audio preservation, decoding, and in-app playback. They do not measure radio throughput.
