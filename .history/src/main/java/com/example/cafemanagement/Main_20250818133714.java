package com.example.cafemanagement;

import javax.swing.SwingUtilities;

public class Main {
    public static void main(String[] args) {
        // Show login dialog
        LoginDialog loginDialog = new LoginDialog(null);
        loginDialog.setVisible(true);

        User loggedIn = loginDialog.getLoggedInUser();

        if (loggedIn != null) {
            ModernCafeUI ui = new ModernCafeUI(loggedIn); // ✅ pass the User
            ui.setVisible(true);
        } else {
            System.out.println("Login cancelled or failed.");
        }
    }
}
