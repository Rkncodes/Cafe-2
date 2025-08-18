package com.example.cafemanagement;

import javax.swing.*;

public class Main {
    public static void main(String[] args) {
        // Launch Login Dialog with null parent
        SwingUtilities.invokeLater(() -> {
            new LoginDialog(null).setVisible(true);
        });
    }
}
