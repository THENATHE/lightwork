package com.thenathe.lightwork.lighting.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import net.fabricmc.loader.api.Version;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

class SodiumGateTest {
    /** From the Sodium that the lighting module is built against. */
    private static ClassNode read(String name) throws IOException {
        var node = new ClassNode();

        try (var stream = SodiumGateTest.class.getResourceAsStream("/" + name.replace('.', '/') + ".class")) {
            new ClassReader(stream).accept(node, ClassReader.SKIP_CODE);
        }

        return node;
    }

    @Test
    @DisplayName("open with the Sodium it is built against, and with later ones that look the same")
    void openWithSodium() throws Exception {
        assertEquals(SodiumGate.State.OPEN, SodiumGate.check(Version.parse("0.9.4+mc26.4"), SodiumGateTest::read));
        assertEquals(SodiumGate.State.OPEN, SodiumGate.check(Version.parse("0.10.0+mc26.4"), SodiumGateTest::read));
    }

    @Test
    @DisplayName("closed without Sodium, whose classes aren't looked for then")
    void closedWithoutSodium() {
        assertEquals(SodiumGate.State.NO_SODIUM, SodiumGate.check(null, name -> {
            throw new AssertionError(name);
        }));
    }

    @Test
    @DisplayName("closed with an older Sodium")
    void closedWithAnOlderSodium() throws Exception {
        assertEquals(SodiumGate.State.OTHER_SODIUM, SodiumGate.check(Version.parse("0.9.3+mc26.4"), SodiumGateTest::read));
    }

    @Test
    @DisplayName("closed when something that a mixin needs is gone")
    void closedWithAChangedSodium() throws Exception {
        Version version = Version.parse("0.10.0+mc26.4");

        SodiumGate.MEMBERS.forEach((owner, members) -> members.forEach(member -> assertEquals(
                SodiumGate.State.OTHER_SODIUM,
                SodiumGate.check(version, name -> {
                    ClassNode node = read(name);

                    if (name.equals(owner)) {
                        node.methods.removeIf(method -> method.name.equals(member));
                        node.fields.removeIf(field -> field.name.equals(member));
                    }

                    return node;
                }),
                owner + "." + member
        )));
        assertEquals(SodiumGate.State.OTHER_SODIUM, SodiumGate.check(version, name -> {
            throw new ClassNotFoundException(name);
        }));
    }
}
