// Encodes raw 8-bit RGB or RGBA pixels as a lossless JPEG XL with libjxl's encoder, through the
// JDK's foreign function API. For scripts/make-format-matrix.sh, since ImageMagick here cannot
// write JPEG XL.
//
//   java --enable-native-access=ALL-UNNAMED scripts/WriteJxl.java \
//       <raw-file>[,<raw-file>...] <width> <height> <channels 3|4> <out.jxl>
//
// Several raw files, comma-separated, make an animation, a quarter of a second a frame.
// A JDK 25 compact source file (JEP 512): no build step, nothing outside java.base.

import static java.lang.foreign.ValueLayout.*;

static final Linker LINKER = Linker.nativeLinker();
static SymbolLookup jxl;

/** A libjxl function: it returns {@code result} (null for void) and takes {@code args}. */
static MethodHandle fn(String name, MemoryLayout result, MemoryLayout... args) {
    MemorySegment symbol = jxl.find(name).orElseThrow(() -> new IllegalStateException("libjxl has no " + name));
    return LINKER.downcallHandle(
            symbol, result == null ? FunctionDescriptor.ofVoid(args) : FunctionDescriptor.of(result, args));
}

/** Calls a libjxl function that returns a JxlEncoderStatus, which must be JXL_ENC_SUCCESS (0). */
static void ok(String name, MethodHandle handle, Object... args) throws Throwable {
    int status = (int) handle.invokeWithArguments(args);
    if (status != 0) throw new IllegalStateException(name + " returned " + status);
}

static SymbolLookup load(Arena arena) {
    for (String name : List.of("libjxl.so.0.12", "libjxl.so.0.11", "libjxl.so")) {
        try {
            return SymbolLookup.libraryLookup(name, arena);
        } catch (IllegalArgumentException notThere) {
            // the next one
        }
    }
    throw new IllegalStateException("no libjxl (libjxl.so.0.12, libjxl.so.0.11 or libjxl.so)");
}

void main(String[] args) throws Throwable {
    if (args.length != 5) {
        System.err.println("usage: java scripts/WriteJxl.java <raw-file>[,<raw-file>...] <width> <height> <channels 3|4> <out.jxl>");
        System.exit(2);
    }
    String[] raws = args[0].split(",");
    int width = Integer.parseInt(args[1]);
    int height = Integer.parseInt(args[2]);
    int channels = Integer.parseInt(args[3]);
    Path out = Path.of(args[4]);

    try (Arena arena = Arena.ofConfined()) {
        jxl = load(arena);
        MethodHandle create = fn("JxlEncoderCreate", ADDRESS, ADDRESS);
        MethodHandle initBasicInfo = fn("JxlEncoderInitBasicInfo", null, ADDRESS);
        MethodHandle setBasicInfo = fn("JxlEncoderSetBasicInfo", JAVA_INT, ADDRESS, ADDRESS);
        MethodHandle setToSrgb = fn("JxlColorEncodingSetToSRGB", null, ADDRESS, JAVA_INT);
        MethodHandle setColorEncoding = fn("JxlEncoderSetColorEncoding", JAVA_INT, ADDRESS, ADDRESS);
        MethodHandle settingsCreate = fn("JxlEncoderFrameSettingsCreate", ADDRESS, ADDRESS, ADDRESS);
        MethodHandle setLossless = fn("JxlEncoderSetFrameLossless", JAVA_INT, ADDRESS, JAVA_INT);
        MethodHandle initFrameHeader = fn("JxlEncoderInitFrameHeader", null, ADDRESS);
        MethodHandle setFrameHeader = fn("JxlEncoderSetFrameHeader", JAVA_INT, ADDRESS, ADDRESS);
        MethodHandle addImageFrame = fn("JxlEncoderAddImageFrame", JAVA_INT, ADDRESS, ADDRESS, ADDRESS, JAVA_LONG);
        MethodHandle closeInput = fn("JxlEncoderCloseInput", null, ADDRESS);
        MethodHandle processOutput = fn("JxlEncoderProcessOutput", JAVA_INT, ADDRESS, ADDRESS, ADDRESS);

        MemorySegment enc = (MemorySegment) create.invoke(MemorySegment.NULL);
        // JxlBasicInfo, at the offsets libjxl 0.11 and 0.12 lay it out.
        MemorySegment info = arena.allocate(512);
        initBasicInfo.invoke(info);
        info.set(JAVA_INT, 4, width);
        info.set(JAVA_INT, 8, height);
        info.set(JAVA_INT, 12, 8); // bits_per_sample
        info.set(JAVA_INT, 36, 1); // uses_original_profile (lossless)
        if (channels == 4) {
            info.set(JAVA_INT, 56, 1); // num_extra_channels
            info.set(JAVA_INT, 60, 8); // alpha_bits
        }
        if (raws.length > 1) {
            info.set(JAVA_INT, 44, 1); // have_animation
            info.set(JAVA_INT, 80, 1000); // tps_numerator: ticks are milliseconds
            info.set(JAVA_INT, 84, 1); // tps_denominator
        }
        ok("JxlEncoderSetBasicInfo", setBasicInfo, enc, info);
        MemorySegment color = arena.allocate(256);
        setToSrgb.invoke(color, 0);
        ok("JxlEncoderSetColorEncoding", setColorEncoding, enc, color);
        MemorySegment settings = (MemorySegment) settingsCreate.invoke(enc, MemorySegment.NULL);
        ok("JxlEncoderSetFrameLossless", setLossless, settings, 1);
        // JxlPixelFormat: num_channels, JXL_TYPE_UINT8 (2), JXL_NATIVE_ENDIAN (0), then a size_t align.
        MemorySegment format = arena.allocate(24, 8);
        format.set(JAVA_INT, 0, channels);
        format.set(JAVA_INT, 4, 2);
        for (String raw : raws) {
            if (raws.length > 1) {
                MemorySegment header = arena.allocate(128);
                initFrameHeader.invoke(header);
                header.set(JAVA_INT, 0, 250); // duration, in ticks
                ok("JxlEncoderSetFrameHeader", setFrameHeader, settings, header);
            }
            byte[] pixels = Files.readAllBytes(Path.of(raw));
            MemorySegment buffer = arena.allocateFrom(JAVA_BYTE, pixels);
            ok("JxlEncoderAddImageFrame", addImageFrame, settings, format, buffer, (long) pixels.length);
        }
        closeInput.invoke(enc);
        long size = 1 << 20;
        MemorySegment buffer = arena.allocate(size);
        MemorySegment next = arena.allocateFrom(ADDRESS, buffer);
        MemorySegment avail = arena.allocateFrom(JAVA_LONG, size);
        ok("JxlEncoderProcessOutput", processOutput, enc, next, avail);
        Files.write(out, buffer.asSlice(0, size - avail.get(JAVA_LONG, 0)).toArray(JAVA_BYTE));
    }
}
