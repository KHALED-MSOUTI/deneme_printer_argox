# Argox OS-214 Plus Android USB Print Sample

This repo includes a minimal Android activity that discovers a USB printer interface and
sends a PPLB/EPL2-style label to the Argox OS-214 Plus.

## Notes
- The activity targets USB host mode (wired OTG). Bluetooth/serial is not included.
- Replace the label commands in `buildPplbLabel` with your own label layout.
- Ensure the printer is set to the PPLB/PPLA language to match the commands.
