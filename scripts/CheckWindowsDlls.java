// Fails when an executable or DLL in a Windows app image needs a DLL that is neither in the image
// nor part of Windows itself.
//
// GitHub's Windows runners have the Visual C++ runtime installed system-wide, so a smoke test there
// never misses it; a clean Windows does. 0.2.0's MSI shipped no vcruntime140.dll, vcruntime140_1.dll
// or msvcp140.dll, and its Mirada.exe failed to start with STATUS_DLL_NOT_FOUND (0xC0000135) in
// winget's validation. This reads every PE file's import table (and its delay-load table) instead of
// running anything, so it catches what the runner would have hidden, on any platform.
//
//   java scripts/CheckWindowsDlls.java <app-image-dir>
//
// A JDK 25 compact source file (JEP 512): no build step, nothing outside java.base.

// DLLs every Windows 10 and 11 has. A name not here and not in the image fails the check: add one
// only when it really ships with Windows (not with a redistributable).
static final Set<String> SYSTEM = Set.of(
        "advapi32.dll", "bcrypt.dll", "comctl32.dll", "comdlg32.dll", "crypt32.dll", "d2d1.dll",
        "d3d11.dll", "d3d9.dll", "dbghelp.dll", "dwmapi.dll", "dwrite.dll", "dxgi.dll", "gdi32.dll",
        "gdiplus.dll", "imm32.dll", "iphlpapi.dll", "kernel32.dll", "msimg32.dll", "msvcrt.dll",
        "mswsock.dll", "ncrypt.dll", "netapi32.dll", "ntdll.dll", "ole32.dll", "oleaut32.dll",
        "powrprof.dll", "psapi.dll", "rpcrt4.dll", "secur32.dll", "setupapi.dll", "shcore.dll",
        "shell32.dll", "shlwapi.dll", "ucrtbase.dll", "uiautomationcore.dll", "urlmon.dll",
        "user32.dll", "userenv.dll", "uxtheme.dll", "version.dll", "winhttp.dll", "wininet.dll",
        "winmm.dll", "winspool.drv", "ws2_32.dll", "wtsapi32.dll", "windowscodecs.dll");

static boolean isSystem(String name) {
    // The universal C runtime's API sets are part of Windows 10 and later.
    return SYSTEM.contains(name) || name.startsWith("api-ms-win-") || name.startsWith("ext-ms-");
}

/** A section's span: where it sits in memory and in the file. */
record Span(long size, long address, long rawSize, long raw) {}

/** The DLL names a PE file imports, eagerly or delay-loaded, lower-cased; null if not a PE file. */
static List<String> imports(Path path) throws IOException {
    byte[] bytes = Files.readAllBytes(path);
    ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    if (bytes.length < 0x40 || bytes[0] != 'M' || bytes[1] != 'Z') return null;
    int pe = data.getInt(0x3C);
    if (pe < 0
            || pe + 4 > bytes.length
            || bytes[pe] != 'P'
            || bytes[pe + 1] != 'E'
            || bytes[pe + 2] != 0
            || bytes[pe + 3] != 0) return null;
    int sections = Short.toUnsignedInt(data.getShort(pe + 6));
    int optionalSize = Short.toUnsignedInt(data.getShort(pe + 20));
    int optional = pe + 24;
    int magic = Short.toUnsignedInt(data.getShort(optional));
    long imageBase;
    int directories;
    if (magic == 0x20B) { // PE32+
        imageBase = data.getLong(optional + 24);
        directories = optional + 112;
    } else {
        imageBase = u32(data, optional + 28);
        directories = optional + 96;
    }
    int table = optional + optionalSize;
    List<Span> spans = new ArrayList<>();
    for (int i = 0; i < sections; i++) {
        int at = table + 40 * i + 8;
        spans.add(new Span(u32(data, at), u32(data, at + 4), u32(data, at + 8), u32(data, at + 12)));
    }

    List<String> names = new ArrayList<>();
    long rva = u32(data, directories + 8 * 1);
    if (rva != 0) {
        int at = offset(path, spans, rva);
        while (true) {
            boolean empty = true;
            for (int i = 0; i < 5; i++) empty &= data.getInt(at + 4 * i) == 0;
            if (empty) break;
            names.add(nameAt(path, bytes, spans, u32(data, at + 12)));
            at += 20;
        }
    }
    rva = u32(data, directories + 8 * 13);
    if (rva != 0) {
        int at = offset(path, spans, rva);
        while (true) {
            long attributes = u32(data, at);
            long name = u32(data, at + 4);
            if (name == 0) break;
            // Attribute bit 0 says the fields are RVAs; old linkers wrote addresses.
            names.add(nameAt(path, bytes, spans, (attributes & 1) != 0 ? name : name - imageBase));
            at += 32;
        }
    }
    return names;
}

static long u32(ByteBuffer data, int at) {
    return Integer.toUnsignedLong(data.getInt(at));
}

static int offset(Path path, List<Span> spans, long rva) {
    for (Span s : spans) {
        if (s.address() <= rva && rva < s.address() + Math.max(s.size(), s.rawSize())) {
            return Math.toIntExact(s.raw() + rva - s.address());
        }
    }
    throw new IllegalArgumentException(path + ": address 0x" + Long.toHexString(rva) + " is in no section");
}

static String nameAt(Path path, byte[] bytes, List<Span> spans, long rva) {
    int start = offset(path, spans, rva);
    int end = start;
    while (end < bytes.length && bytes[end] != 0) end++;
    if (end == bytes.length) throw new IllegalArgumentException(path + ": unterminated name at " + start);
    return new String(bytes, start, end - start, StandardCharsets.US_ASCII).toLowerCase(Locale.ROOT);
}

void main(String[] args) throws IOException {
    if (args.length != 1) {
        System.err.println("usage: java scripts/CheckWindowsDlls.java <app-image-dir>");
        System.exit(2);
    }
    Path root = Path.of(args[0]);
    Map<String, Path> files = new TreeMap<>();
    try (Stream<Path> walk = Files.walk(root)) {
        for (Path p : (Iterable<Path>) walk::iterator) {
            String entry = p.getFileName().toString().toLowerCase(Locale.ROOT);
            if (!Files.isDirectory(p) && (entry.endsWith(".exe") || entry.endsWith(".dll"))) files.put(entry, p);
        }
    }
    if (files.keySet().stream().noneMatch(name -> name.endsWith(".exe"))) {
        System.err.println("no executable in " + args[0]);
        System.exit(1);
    }
    int failures = 0;
    for (Map.Entry<String, Path> file : files.entrySet()) {
        List<String> needed = imports(file.getValue());
        if (needed == null) continue;
        for (String dll : needed) {
            if (!files.containsKey(dll) && !isSystem(dll)) {
                System.out.println("::error::" + root.relativize(file.getValue()) + " needs " + dll
                        + ", which is neither in the image nor part of Windows");
                failures++;
            }
        }
    }
    if (failures > 0) {
        System.out.flush();
        System.err.println(failures + " missing DLL(s)");
        System.exit(1);
    }
    System.out.println("Windows DLLs: all " + files.size() + " files' imports are in the image or in Windows");
}
