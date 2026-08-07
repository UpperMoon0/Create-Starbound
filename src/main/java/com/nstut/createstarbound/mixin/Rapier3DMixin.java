package com.nstut.createstarbound.mixin;

import net.minecraft.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

@Mixin(targets = "dev.ryanhcode.sable.physics.impl.rapier.Rapier3D", remap = false)
public class Rapier3DMixin {

    @Inject(method = "loadLibrary", at = @At("HEAD"), cancellable = true)
    private static void onLoadLibraryOptimized(CallbackInfo ci) {
        String arch;
        if (System.getProperty("os.arch").equals("arm") || System.getProperty("os.arch").startsWith("aarch64")) {
            arch = "aarch64";
        } else {
            arch = "x86_64";
        }

        Util.OS os = Util.getPlatform();
        String ext = "";
        if (os == Util.OS.WINDOWS) {
            ext = ".dll";
        } else if (os == Util.OS.OSX) {
            ext = ".dylib";
        } else {
            ext = ".so";
        }
        
        String nativeName = "sable_rapier_" + arch + "_" + os.name().toLowerCase() + "_opt" + ext;
        if (os == Util.OS.WINDOWS) {
            nativeName = "sable_rapier_" + arch + "_windows_opt.dll";
        } else if (os == Util.OS.OSX) {
            nativeName = "sable_rapier_" + arch + "_macos_opt.dylib";
        } else {
            nativeName = "sable_rapier_" + arch + "_linux_opt.so";
        }

        try {
            // First try loading local DEV compiled DLL from target/release
            Path localDevPath = Paths.get("sable_physics_opt", "target", "release", "sable_rapier_opt" + ext).toAbsolutePath();
            if (!Files.exists(localDevPath)) {
                localDevPath = Paths.get("..", "Create-Starbound", "sable_physics_opt", "target", "release", "sable_rapier_opt" + ext).toAbsolutePath();
            }

            if (Files.exists(localDevPath)) {
                System.out.println("[Create-Starbound] Found local DEV optimized Sable Rapier at " + localDevPath);
                System.out.println("[Create-Starbound] Loading optimized Sable Rapier from " + localDevPath);
                System.load(localDevPath.toString());
                ci.cancel();
                return;
            }

            // Fallback to loading from resources in mod jar
            try (InputStream is = Rapier3DMixin.class.getResourceAsStream("/natives/sable_rapier_opt/" + nativeName)) {
                if (is != null) {
                    Path tempDir = Files.createTempDirectory("sable_rapier_opt");
                    Path tempFile = tempDir.resolve(nativeName);
                    Files.copy(is, tempFile, StandardCopyOption.REPLACE_EXISTING);

                    System.out.println("[Create-Starbound] Loading bundled optimized Sable Rapier from " + tempFile);
                    System.load(tempFile.toAbsolutePath().toString());
                    ci.cancel();
                    return;
                }
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
        System.err.println("[Create-Starbound] Failed to load optimized Sable DLL, falling back to original");
    }
}
