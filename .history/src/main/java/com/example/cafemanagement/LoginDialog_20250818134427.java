package com.example.cafemanagement;

import javax.swing.*;
import java.awt.*;

public class LoginDialog extends JDialog {
    private JTextField usernameField;
    private JPasswordField passwordField;
    private boolean authenticated = false;
    private User loggedInUser;
    private User loggedInUser;  // store the logged-in user


    public LoginDialog(JFrame parent) {
        super(parent, "Login", true);
        setSize(350, 200);
        setLocationRelativeTo(parent);

        JPanel panel = new JPanel(new GridLayout(3, 2, 10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Username
        panel.add(new JLabel("Username:"));
        usernameField = new JTextField();
        panel.add(usernameField);

        // Password
        panel.add(new JLabel("Password:"));
        passwordField = new JPasswordField();
        panel.add(passwordField);

        // Buttons
        JButton loginBtn = new JButton("Login");
        loginBtn.addActionListener(e -> attemptLogin());

        JButton cancelBtn = new JButton("Cancel");
        cancelBtn.addActionListener(e -> dispose());

        panel.add(loginBtn);
        panel.add(cancelBtn);

        add(panel);
    }

    private void attemptLogin() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword()).trim();

        UserDAO dao = new UserDAO();
        if (dao.validateLogin(username, password)) {
            authenticated = true;
            loggedInUser = dao.findByUsername(username);
            JOptionPane.showMessageDialog(this, "Welcome " + loggedInUser.getUsername());
            dispose();
        } else {
            JOptionPane.showMessageDialog(this, "Invalid credentials!", "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public boolean isAuthenticated() { return authenticated; }
    public User getLoggedInUser() { return loggedInUser; }
}
