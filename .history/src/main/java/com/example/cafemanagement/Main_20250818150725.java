package com.example.cafemanagement;

import javax.swing.SwingUtilities;

public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            // TODO: Replace with your login flow if you have one
            new ModernCafeUI(null).setVisible(true);
        });
    }
}
