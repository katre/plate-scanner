# How R8 makes the release app smaller. The libraries bring their own rules for the code
# that they need to keep.

# Keep the names, so that crash logs are readable. The source code is public anyway.
-dontobfuscate
