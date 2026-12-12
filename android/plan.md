# Android package

1. Verify the build toolchain and keep build outputs inside Forwardix.
2. Implement and test SMS normalization, deposit parsing and message rendering before wiring the receiver.
3. Store accepted deposits locally, then dispatch them through the Bale API with a persistent network job. Surface delivery status in the app.
4. Add configuration and a test message, and build and verify a signed package. Live SMS reception and Bale delivery require a configured phone.
