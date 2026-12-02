# 0.51.0

A direct or segmented download no longer continues into a missing partial file. If that file is gone, the transfer starts again instead of leaving holes. A partial response whose announced size does not match the file is rejected. The written file is synced before it is treated as complete.

Playback speed is remembered for the current title. The next title keeps its own speed, or normal speed if it has none.
