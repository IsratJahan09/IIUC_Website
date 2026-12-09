package com.iiuc.ums.shared.demo;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DemoPasswordRuleTest {

    @Test
    void demoDataNeedsAStrongPasswordFromTheEnvironment() {
        assertThat(DemoDataInitializer.isStrong(null)).isFalse();
        assertThat(DemoDataInitializer.isStrong("short1A")).isFalse();
        assertThat(DemoDataInitializer.isStrong("alllowercase123")).isFalse();
        assertThat(DemoDataInitializer.isStrong("Chittagong2026")).isTrue();
    }
}
