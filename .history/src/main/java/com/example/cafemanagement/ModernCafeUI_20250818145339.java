package com.example.cafemanagement;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.ItemEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.*;
import java.util.regex.Pattern;
import java.util.Locale;
import java.awt.print.PrinterJob;
import java.awt.print.Printable;
import java.awt.print.PageFormat;
import java.awt.print.PrinterException;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.awt.datatransfer.StringSelection;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;


/**
 * ModernCafeUI (Supercharged)
 * - Dark/Light toggle (FlatLaf)
 * - Clear Cart button
 * - Small +/-/remove controls
 * - High-quality image scaling
 * - LRU image cache (bounded)
 * - Checkout validation (name/phone)
 * - Rich invoice UI with:
 *   * Order ID, date/time
 *   * Customer, table, payment
 *   * Itemized lines, totals
 *   * UPI link + QR code (dynamic)
 *   * Save as PNG snapshot
 *   * Copy UPI link / Copy total
 * - Enter-to-search; category filter is live
 * - Robust null/error handling
 */
public class ModernCafeUI extends JFrame {
    // ---- Business constants (EDIT THESE) ----
    private static final double TAX_RATE = 0.10;                 // 10% tax
    private static final int MAX_TABLES = 50;                    // max tables
    private static final Locale CURRENCY_LOCALE = new Locale("en", "IN");
    private static final String MERCHANT_UPI_ID = "merchant@upi"; // <-- put your VPA here
    private static final String MERCHANT_NAME = "Cafe Manager";   // Display name in UPI app
    private static final String GSTIN = "XXABCDE1234F1Z5";        // Optional: show on invoice
    private static final String CAFE_NAME = "☕ Cafe Manager";
    private static final String CAFE_ADDRESS = "MG Road, Bengaluru, KA 560001";
    private static final String CAFE_PHONE = "+91 90000 00000";
    private static final String INVOICE_FOOTER = "Thanks for visiting! Follow us @CafeManager";
    private JLabel qrLabel;   // global QR label reference

    // ---- UI State ----
    private JTextField searchField;
    private JComboBox<String> categoryCombo;
    private JPanel productsGrid;
    private JScrollPane gridScroll;
    private JLabel headerTitle;
    private JToggleButton themeToggle;

    // ---- Data / Services ----
    private ProductDAO productDAO;

    // ---- Cart support ----
    private CartManager cartManager;
    private JPanel cartItemsPanel;
    private JLabel totalLabel;
    private JLabel tableLabel; // reflects current table number in header
    private JButton clearCartBtn;

    // ---- Caching (LRU) ----
    private final Map<String, ImageIcon> imageCache = new LinkedHashMap<>(128, 0.75f, true) {
        private static final int MAX_ENTRIES = 128;
        @Override protected boolean removeEldestEntry(Map.Entry<String, ImageIcon> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    public ModernCafeUI() {
        // Default to Light theme (toggle allows switching)
        FlatLightLaf.setup();

        productDAO = new ProductDAO();
        cartManager = new CartManager();

        setTitle("★ Cafe Manager");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1280, 800);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));
        ((JComponent) getContentPane()).setBorder(new EmptyBorder(8, 8, 8, 8));

        add(createTopBar(), BorderLayout.NORTH);
        add(createCenterPanel(), BorderLayout.CENTER);
        add(createCartPanel(), BorderLayout.EAST);

        reloadProducts(null, null);
        refreshCartUI();
    }

    // -----------------------------
    // Top Bar
    // -----------------------------
    private JComponent createTopBar() {
        JPanel top = new JPanel(new BorderLayout(10, 10));
        top.setBorder(new EmptyBorder(8, 8, 8, 8));

        headerTitle = new JLabel(CAFE_NAME);
        headerTitle.setFont(new Font("SansSerif", Font.BOLD, 26));
        headerTitle.setForeground(Color.BLACK);
        headerTitle.setOpaque(true);
        top.add(headerTitle, BorderLayout.WEST);

        JPanel center = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        searchField = new JTextField(30);
        searchField.setToolTipText("Search products… (press Enter)");
        // Enter to search
        searchField.addActionListener(e -> onSearch());

        JButton searchBtn = createPrimaryButton("Search");
        searchBtn.setMnemonic(KeyEvent.VK_S);
        searchBtn.addActionListener(e -> onSearch());

        center.add(searchField);
        center.add(searchBtn);

        categoryCombo = new JComboBox<>(new String[]{"All", "Coffee", "Snacks", "Dessert", "Beverage"});
        categoryCombo.addActionListener(e -> reloadProducts(getCurrentSearchQuery(), getCurrentCategoryFilter()));
        center.add(new JLabel("Category:"));
        center.add(categoryCombo);

        top.add(center, BorderLayout.CENTER);

        JPanel rightPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));

        // Theme toggle
        themeToggle = new JToggleButton("🌙 Dark Mode");
        themeToggle.setFocusPainted(false);
        themeToggle.addItemListener(ev -> {
            boolean dark = ev.getStateChange() == ItemEvent.SELECTED;
            switchTheme(dark);
        });
        rightPanel.add(themeToggle);

        JButton refreshBtn = createSecondaryButton("🔄 Refresh");
        refreshBtn.addActionListener(e -> reloadProducts(getCurrentSearchQuery(), getCurrentCategoryFilter()));
        rightPanel.add(refreshBtn);

        JButton add = createPrimaryButton("➕ Add Product");
        add.addActionListener(e -> openAddProductDialog());
        rightPanel.add(add);

        top.add(rightPanel, BorderLayout.EAST);

        return top;
    }

    private void switchTheme(boolean dark) {
        try {
            if (dark) {
                UIManager.setLookAndFeel(new FlatDarkLaf());
                themeToggle.setText("☀️ Light Mode");
            } else {
                UIManager.setLookAndFeel(new FlatLightLaf());
                themeToggle.setText("🌙 Dark Mode");
            }
            SwingUtilities.updateComponentTreeUI(this);
        } catch (UnsupportedLookAndFeelException ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(this, "Failed to switch theme: " + ex.getMessage());
        }
    }

    // -----------------------------
    // Center Grid
    // -----------------------------
    private JComponent createCenterPanel() {
        productsGrid = new JPanel();
        productsGrid.setLayout(new WrapLayout(FlowLayout.LEFT, 20, 20));
        gridScroll = new JScrollPane(productsGrid);
        gridScroll.getVerticalScrollBar().setUnitIncrement(16);
        gridScroll.setBorder(BorderFactory.createEmptyBorder());
        return gridScroll;
    }

    // -----------------------------
    // Cart Panel
    // -----------------------------
    private JComponent createCartPanel() {
        JPanel cart = new JPanel(new BorderLayout(10, 10));
        cart.setPreferredSize(new Dimension(420, 0));
        cart.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(180, 180, 180), 1),
                new EmptyBorder(15, 15, 15, 15)
        ));
        cart.setBackground(new Color(245, 245, 245));

        // Header with icon and title
        JPanel headerPanel = new JPanel(new BorderLayout());
        JLabel title = new JLabel("🛒 Order Summary");
        title.setFont(new Font("SansSerif", Font.BOLD, 22));
        title.setBorder(new EmptyBorder(0, 0, 10, 0));
        headerPanel.add(title, BorderLayout.CENTER);

        tableLabel = new JLabel("Table: 1");
        tableLabel.setFont(new Font("SansSerif", Font.PLAIN, 14));
        tableLabel.setForeground(new Color(70, 70, 70));
        headerPanel.add(tableLabel, BorderLayout.EAST);

        cart.add(headerPanel, BorderLayout.NORTH);

        // Cart items
        cartItemsPanel = new JPanel();
        cartItemsPanel.setLayout(new BoxLayout(cartItemsPanel, BoxLayout.Y_AXIS));
        cartItemsPanel.setBorder(new EmptyBorder(10, 0, 10, 0));

        JScrollPane scroll = new JScrollPane(cartItemsPanel);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        cart.add(scroll, BorderLayout.CENTER);

        // Footer
        JPanel footerPanel = new JPanel(new BorderLayout(10, 10));
        footerPanel.setBorder(new EmptyBorder(10, 0, 0, 0));

        totalLabel = new JLabel("<html><b>Subtotal:</b> ₹0.00<br>" +
                "<b>Tax (10%):</b> ₹0.00<br>" +
                "<b style='font-size:14px'>Total:</b> <b style='font-size:16px;color:#2E7D32'>₹0.00</b></html>");
        totalLabel.setFont(new Font("SansSerif", Font.PLAIN, 13));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));

        clearCartBtn = createDangerButton("Clear Cart");
        clearCartBtn.addActionListener(e -> {
            if (!cartManager.isEmpty()) {
                int ok = JOptionPane.showConfirmDialog(this, "Clear all items?", "Confirm", JOptionPane.YES_NO_OPTION);
                if (ok == JOptionPane.YES_OPTION) {
                    cartManager.clearCart();
                    refreshCartUI();
                }
            }
        });

        JButton checkoutBtn = createSuccessButton("Proceed to Checkout");
        checkoutBtn.setMnemonic(KeyEvent.VK_ENTER);
        checkoutBtn.addActionListener(e -> showCheckoutDialog());

        buttons.add(clearCartBtn);
        buttons.add(checkoutBtn);

        footerPanel.add(totalLabel, BorderLayout.CENTER);
        footerPanel.add(buttons, BorderLayout.SOUTH);
        cart.add(footerPanel, BorderLayout.SOUTH);

        return cart;
    }

    // -----------------------------
    // Buttons
    // -----------------------------
    private JButton createPrimaryButton(String text) {
        JButton btn = new JButton(text);
        styleButton(btn, new Color(0, 123, 255), Color.WHITE);
        return btn;
    }

    private JButton createSecondaryButton(String text) {
        JButton btn = new JButton(text);
        styleButton(btn, new Color(108, 117, 125), Color.WHITE);
        return btn;
    }

    private JButton createSuccessButton(String text) {
        JButton btn = new JButton(text);
        styleButton(btn, new Color(46, 125, 50), Color.WHITE);
        return btn;
    }

    private JButton createDangerButton(String text) {
        JButton btn = new JButton(text);
        styleButton(btn, new Color(220, 53, 69), Color.WHITE);
        return btn;
    }

    private JButton createSmallIconButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("SansSerif", Font.BOLD, 11));
        btn.setFocusPainted(false);
        btn.setBackground(new Color(230, 230, 230));
        btn.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private void styleButton(JButton btn, Color bg, Color fg) {
        btn.setFont(new Font("SansSerif", Font.BOLD, 14));
        btn.setFocusPainted(false);
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseEntered(java.awt.event.MouseEvent evt) {
                btn.setBackground(darken(bg, 0.15f));
            }
            public void mouseExited(java.awt.event.MouseEvent evt) {
                btn.setBackground(bg);
            }
        });
    }

    private static Color darken(Color c, float amount) {
        int r = Math.max(0, (int) (c.getRed() * (1 - amount)));
        int g = Math.max(0, (int) (c.getGreen() * (1 - amount)));
        int b = Math.max(0, (int) (c.getBlue() * (1 - amount)));
        return new Color(r, g, b);
    }

    // -----------------------------
    // Search/Reload
    // -----------------------------
    private void onSearch() {
        String q = searchField.getText().trim();
        String cat = (String) categoryCombo.getSelectedItem();
        if ("All".equals(cat)) cat = null;
        reloadProducts(q.isEmpty() ? null : q, cat);
    }

    private void reloadProducts(String q, String category) {
        productsGrid.removeAll();
        List<Product> list;
        try {
            list = productDAO.findAll();
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(this, "Failed to load products: " + ex.getMessage());
            list = Collections.emptyList();
        }

        int count = 0;
        for (Product p : list) {
            if (q != null && !p.getName().toLowerCase().contains(q.toLowerCase())) continue;
            if (category != null && !category.equalsIgnoreCase(p.getCategory())) continue;
            productsGrid.add(createProductCard(p));
            count++;
        }
        if (count == 0) {
            JLabel empty = new JLabel("<html><center>No products match your filter.<br>Try a different search or category.</center></html>", SwingConstants.CENTER);
            empty.setForeground(Color.GRAY);
            empty.setPreferredSize(new Dimension(400, 120));
            productsGrid.add(empty);
        }
        productsGrid.revalidate();
        productsGrid.repaint();
    }

    private JComponent createProductCard(Product p) {
        JPanel card = new JPanel(new BorderLayout());
        card.setPreferredSize(new Dimension(240, 320));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 220, 220), 1, true),
                new EmptyBorder(8, 8, 8, 8)
        ));
        card.setBackground(Color.WHITE);
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        card.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseEntered(java.awt.event.MouseEvent evt) {
                card.setBorder(BorderFactory.createLineBorder(new Color(180, 180, 180), 2, true));
            }
            public void mouseExited(java.awt.event.MouseEvent evt) {
                card.setBorder(BorderFactory.createLineBorder(new Color(220, 220, 220), 1, true));
            }
        });

        JLabel imgLabel = new JLabel();
        imgLabel.setHorizontalAlignment(SwingConstants.CENTER);
        imgLabel.setPreferredSize(new Dimension(220, 160));
        ImageIcon icon = loadImageIconCached(p.getImagePath(), 220, 160);
        if (icon != null) imgLabel.setIcon(icon);
        else imgLabel.setText("<html><center>No Image</center></html>");
        card.add(imgLabel, BorderLayout.NORTH);

        JPanel info = new JPanel(new BorderLayout(5, 5));
        info.setOpaque(false);
        JLabel name = new JLabel("<html><b>" + p.getName() + "</b></html>");
        name.setFont(new Font("SansSerif", Font.BOLD, 16));
        info.add(name, BorderLayout.NORTH);

        NumberFormat nf = NumberFormat.getCurrencyInstance(CURRENCY_LOCALE);
        JLabel price = new JLabel(nf.format(p.getPrice()));
        price.setFont(new Font("SansSerif", Font.BOLD, 15));
        price.setForeground(new Color(0, 128, 0));
        info.add(price, BorderLayout.WEST);

        JLabel cat = new JLabel(p.getCategory());
        cat.setHorizontalAlignment(SwingConstants.RIGHT);
        cat.setOpaque(true);
        cat.setBackground(new Color(240, 240, 240));
        cat.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        info.add(cat, BorderLayout.EAST);

        card.add(info, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        actions.setOpaque(false);

        JButton addBtn = createPrimaryButton("Add");
        addBtn.addActionListener(e -> {
            cartManager.addProduct(p);
            refreshCartUI();
        });

        JButton edit = createSecondaryButton("Edit");
        edit.addActionListener(e -> openEditDialog(p));

        JButton del = createDangerButton("Delete");
        del.addActionListener(e -> {
            int ok = JOptionPane.showConfirmDialog(ModernCafeUI.this, "Delete " + p.getName() + "?", "Confirm", JOptionPane.YES_NO_OPTION);
            if (ok == JOptionPane.YES_OPTION) {
                boolean success;
                try {
                    success = productDAO.deleteById(p.getId());
                } catch (Exception ex) {
                    success = false;
                    ex.printStackTrace();
                    JOptionPane.showMessageDialog(ModernCafeUI.this, "Delete failed: " + ex.getMessage());
                }
                if (success) {
                    reloadProducts(getCurrentSearchQuery(), getCurrentCategoryFilter());
                } else {
                    JOptionPane.showMessageDialog(ModernCafeUI.this, "Failed to delete product.");
                }
            }
        });

        actions.add(addBtn);
        actions.add(edit);
        actions.add(del);
        card.add(actions, BorderLayout.SOUTH);

        return card;
    }

    // -----------------------------
    // Cart UI
    // -----------------------------
    private void refreshCartUI() {
        cartItemsPanel.removeAll();
        NumberFormat nf = NumberFormat.getCurrencyInstance(CURRENCY_LOCALE);

        if (cartManager.isEmpty()) {
            JLabel emptyLabel = new JLabel("<html><center>Your cart is empty<br>Add items to get started</center></html>");
            emptyLabel.setHorizontalAlignment(SwingConstants.CENTER);
            emptyLabel.setForeground(Color.GRAY);
            emptyLabel.setFont(new Font("SansSerif", Font.ITALIC, 14));
            emptyLabel.setPreferredSize(new Dimension(360, 120));
            cartItemsPanel.add(emptyLabel);
        } else {
            for (Map.Entry<Product, Integer> entry : cartManager.getItems().entrySet()) {
                Product product = entry.getKey();
                int qty = entry.getValue();
                cartItemsPanel.add(createCartItemRow(product, qty, nf));
            }
        }

        String totalText = String.format("<html><b>Subtotal:</b> %s<br>" +
                        "<b>Tax (10%%):</b> %s<br>" +
                        "<b>Total:</b> <b style='font-size:16px;color:#2E7D32'>%s</b></html>",
                nf.format(cartManager.getTotal()),
                nf.format(cartManager.getTax()),
                nf.format(cartManager.getGrandTotal()));

        totalLabel.setText(totalText);
        cartItemsPanel.revalidate();
        cartItemsPanel.repaint();
    }

    private JPanel createCartItemRow(Product product, int qty, NumberFormat nf) {
        JPanel itemRow = new JPanel(new BorderLayout(8, 5));
        itemRow.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 0));

        // Left: optional tiny image + name & unit price
        JPanel leftPanel = new JPanel(new BorderLayout(6, 0));
        leftPanel.setOpaque(false);

        JLabel thumb = new JLabel();
        thumb.setPreferredSize(new Dimension(32, 32));
        ImageIcon tiny = loadImageIconCached(product.getImagePath(), 32, 32);
        if (tiny != null) thumb.setIcon(tiny);
        leftPanel.add(thumb, BorderLayout.WEST);

        JPanel namePrice = new JPanel(new GridLayout(2, 1));
        namePrice.setOpaque(false);
        namePrice.add(new JLabel(product.getName()));
        JLabel priceLabel = new JLabel(nf.format(product.getPrice()) + " each");
        priceLabel.setFont(new Font("SansSerif", Font.PLAIN, 10));
        priceLabel.setForeground(Color.GRAY);
        namePrice.add(priceLabel);
        leftPanel.add(namePrice, BorderLayout.CENTER);
        itemRow.add(leftPanel, BorderLayout.WEST);

        // Center: qty controls
        JPanel qtyPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 0));
        JButton minusBtn = createSmallIconButton("−");
        minusBtn.addActionListener(e -> {
            cartManager.updateQuantity(product, qty - 1);
            refreshCartUI();
        });

        JLabel qtyLabel = new JLabel(String.valueOf(qty));
        qtyLabel.setHorizontalAlignment(SwingConstants.CENTER);
        qtyLabel.setPreferredSize(new Dimension(30, 20));

        JButton plusBtn = createSmallIconButton("+");
        plusBtn.addActionListener(e -> {
            cartManager.updateQuantity(product, qty + 1);
            refreshCartUI();
        });

        qtyPanel.add(minusBtn);
        qtyPanel.add(qtyLabel);
        qtyPanel.add(plusBtn);
        itemRow.add(qtyPanel, BorderLayout.CENTER);

        // Right: total and remove
        JPanel rightPanel = new JPanel(new BorderLayout(5, 0));
        JLabel totalPriceLabel = new JLabel(nf.format(product.getPrice() * qty));
        totalPriceLabel.setHorizontalAlignment(SwingConstants.RIGHT);

        JButton removeBtn = createDangerButton("×");
        removeBtn.setFont(new Font("SansSerif", Font.BOLD, 12));
        removeBtn.addActionListener(e -> {
            cartManager.removeProduct(product);
            refreshCartUI();
        });

        rightPanel.add(totalPriceLabel, BorderLayout.CENTER);
        rightPanel.add(removeBtn, BorderLayout.EAST);
        itemRow.add(rightPanel, BorderLayout.EAST);

        return itemRow;
    }

    // -----------------------------
    // Dialogs
    // -----------------------------
    private void openAddProductDialog() {
        ProductFormDialog d = new ProductFormDialog(this, null);
        d.setVisible(true);
        if (d.isSaved()) {
            try {
                productDAO.insert(d.getProduct());
                reloadProducts(getCurrentSearchQuery(), getCurrentCategoryFilter());
            } catch (Exception e) {
                JOptionPane.showMessageDialog(this, "Error saving product: " + e.getMessage());
            }
        }
    }

    private void openEditDialog(Product p) {
        ProductEditDialog editDialog = new ProductEditDialog(this, p);
        editDialog.setVisible(true);
        if (editDialog.isSaved()) {
            reloadProducts(getCurrentSearchQuery(), getCurrentCategoryFilter());
        }
    }

    private void showCheckoutDialog() {
        if (cartManager.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Cart is empty!");
            return;
        }

        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(new EmptyBorder(10, 10, 10, 10));

        JPanel formPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField nameField = new JTextField(20);
        JTextField phoneField = new JTextField(20);
        JComboBox<String> paymentCombo = new JComboBox<>(new String[]{"Cash", "Card", "UPI", "Online"});
        JSpinner tableSpinner = new JSpinner(new SpinnerNumberModel(1, 1, MAX_TABLES, 1));

        gbc.gridx = 0; gbc.gridy = 0; formPanel.add(new JLabel("Customer Name:"), gbc);
        gbc.gridx = 1; formPanel.add(nameField, gbc);

        gbc.gridx = 0; gbc.gridy = 1; formPanel.add(new JLabel("Phone Number:"), gbc);
        gbc.gridx = 1; formPanel.add(phoneField, gbc);

        gbc.gridx = 0; gbc.gridy = 2; formPanel.add(new JLabel("Payment Method:"), gbc);
        gbc.gridx = 1; formPanel.add(paymentCombo, gbc);

        gbc.gridx = 0; gbc.gridy = 3; formPanel.add(new JLabel("Table Number:"), gbc);
        gbc.gridx = 1; formPanel.add(tableSpinner, gbc);

        panel.add(formPanel, BorderLayout.NORTH);

        JTextArea summary = new JTextArea();
        summary.setEditable(false);
        summary.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        summary.setBorder(new EmptyBorder(10, 10, 10, 10));
        summary.setText(generateOrderSummary());
        panel.add(new JScrollPane(summary), BorderLayout.CENTER);

        int result = JOptionPane.showConfirmDialog(
                this,
                panel,
                "Checkout - Confirm Order",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
        );

        if (result == JOptionPane.OK_OPTION) {
            if (!validateCheckout(nameField.getText(), phoneField.getText())) return;

            // Save into cartManager (existing behavior)
            cartManager.setCustomerInfo(
                    nameField.getText().trim(),
                    phoneField.getText().trim(),
                    (String) paymentCombo.getSelectedItem(),
                    (int) tableSpinner.getValue()
            );

            // Build enhanced invoice model and show rich dialog
            InvoiceData data = buildInvoiceData();
            showInvoiceDialog(data);

            // Update table label from spinner value
            tableLabel.setText("Table: " + (int) tableSpinner.getValue());

            // Clear cart after invoice
            cartManager.clearCart();
            refreshCartUI();
        }
    }

    private boolean validateCheckout(String name, String phone) {
        String n = name == null ? "" : name.trim();
        String p = phone == null ? "" : phone.trim();

        if (n.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please enter customer name.");
            return false;
        }

        // Basic Indian phone validation (10 digits)
        if (!Pattern.matches("\\d{10}", p)) {
            JOptionPane.showMessageDialog(this, "Enter a valid 10-digit phone number.");
            return false;
        }
        return true;
    }

    // -----------------------------
    // Enhanced Invoice (Model + UI)
    // -----------------------------
    private static class InvoiceData {
        String orderId;
        Date date;
        String customerName;
        String customerPhone;
        String paymentMethod;
        int tableNumber;
        List<Line> lines = new ArrayList<>();
        double subtotal;
        double tax;
        double total;
        String upiLink;        // nullable
        BufferedImage qrImage; // nullable

        static class Line {
            String name;
            int qty;
            double unit;
            double lineTotal;
        }
    }

    private InvoiceData buildInvoiceData() {
        NumberFormat nf = NumberFormat.getCurrencyInstance(CURRENCY_LOCALE);
        InvoiceData d = new InvoiceData();
        d.orderId = "INV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        d.date = new Date();
        d.customerName = safe(cartManager.getCustomerName(), "Walk-in");
        d.customerPhone = safe(cartManager.getCustomerPhone(), "-");
        d.paymentMethod = safe(cartManager.getPaymentMethod(), "-");
        d.tableNumber = cartManager.getTableNumber() > 0 ? cartManager.getTableNumber() : 1;

        for (Map.Entry<Product, Integer> e : cartManager.getItems().entrySet()) {
            InvoiceData.Line line = new InvoiceData.Line();
            line.name = e.getKey().getName();
            line.qty = e.getValue();
            line.unit = e.getKey().getPrice();
            line.lineTotal = line.unit * line.qty;
            d.lines.add(line);
        }
        d.subtotal = cartManager.getTotal();
        d.tax = cartManager.getTax(); // uses TAX_RATE internally; ensure it matches
        d.total = cartManager.getGrandTotal();

        // Build UPI link if payment is UPI and merchant VPA is configured
        if ("UPI".equalsIgnoreCase(d.paymentMethod) && MERCHANT_UPI_ID != null && !MERCHANT_UPI_ID.isEmpty()) {
            d.upiLink = createUPILink(d.total, d.orderId);
            d.qrImage = generateQRCode(d.upiLink, 240);
        } else {
            // Fallback: encode a concise invoice text as QR for quick lookup
            String compact = CAFE_NAME + " | " + d.orderId + " | " + formatAmount(d.total);
            d.qrImage = generateQRCode(compact, 240);
        }
        return d;
    }

    private static String formatAmount(double amt) {
        NumberFormat nf = NumberFormat.getCurrencyInstance(CURRENCY_LOCALE);
        return nf.format(amt);
    }

    private static String safe(String s, String def) {
        return (s == null || s.trim().isEmpty()) ? def : s.trim();
    }

    private String createUPILink(double amount, String orderId) {
        // upi://pay?pa=<vpa>&pn=<name>&am=<amount>&tn=<note>&cu=INR
        String pa = urlEnc(MERCHANT_UPI_ID);
        String pn = urlEnc(MERCHANT_NAME);
        String am = urlEnc(String.format(Locale.US, "%.2f", amount));
        String tn = urlEnc("Order " + orderId);
        // You can add tr=<txnRef> if you want
        return "upi://pay?pa=" + pa + "&pn=" + pn + "&am=" + am + "&tn=" + tn + "&cu=INR";
    }

    private static String urlEnc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private BufferedImage generateQRCode(String content, int size) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(content, BarcodeFormat.QR_CODE, size, size);
            int w = matrix.getWidth();
            int h = matrix.getHeight();
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    boolean on = matrix.get(x, y);
                    img.setRGB(x, y, on ? 0xFF000000 : 0x00000000);
                }
            }
            return img;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private void showInvoiceDialog(InvoiceData d) {
        // Build a nice panel that we can also export as PNG
        JDialog dialog = new JDialog(this, "Invoice " + d.orderId, true);
        dialog.setSize(640, 840);
        dialog.setLocationRelativeTo(this);
        dialog.setLayout(new BorderLayout());

        JPanel invoicePanel = new JPanel(new BorderLayout());
        invoicePanel.setBorder(new EmptyBorder(16, 16, 16, 16));
        invoicePanel.setBackground(Color.WHITE);

        // Header
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);

        JPanel cafeBox = new JPanel(new GridLayout(0,1));
        cafeBox.setOpaque(false);
        JLabel t = new JLabel(CAFE_NAME);
        t.setFont(new Font("SansSerif", Font.BOLD, 20));
        cafeBox.add(t);
        cafeBox.add(new JLabel(CAFE_ADDRESS));
        cafeBox.add(new JLabel("Phone: " + CAFE_PHONE + (GSTIN != null ? " | GSTIN: " + GSTIN : "")));
        header.add(cafeBox, BorderLayout.WEST);

        JPanel meta = new JPanel(new GridLayout(0,1));
        meta.setOpaque(false);
        SimpleDateFormat df = new SimpleDateFormat("dd-MMM-yyyy HH:mm");
        meta.add(new JLabel("Order: " + d.orderId));
        meta.add(new JLabel("Date: " + df.format(d.date)));
        header.add(meta, BorderLayout.EAST);

        invoicePanel.add(header, BorderLayout.NORTH);

        // Body: left summary + right QR
        JPanel body = new JPanel(new BorderLayout(12, 0));
        body.setOpaque(false);

        // Left: details + items table
        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));

        left.add(space(6));
        left.add(new JLabel("Customer: " + d.customerName + "   |   Phone: " + d.customerPhone));
        left.add(new JLabel("Table: " + d.tableNumber + "       |   Payment: " + d.paymentMethod));
        left.add(space(8));

        // Items grid
        JPanel items = new JPanel(new GridBagLayout());
        items.setOpaque(false);
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(3, 3, 3, 3);
        g.gridx = 0; g.gridy = 0; g.anchor = GridBagConstraints.WEST;
        items.add(bold("Item"), g);
        g.gridx = 1; items.add(bold("Qty"), g);
        g.gridx = 2; items.add(bold("Unit"), g);
        g.gridx = 3; items.add(bold("Total"), g);

        NumberFormat nf = NumberFormat.getCurrencyInstance(CURRENCY_LOCALE);
        int row = 1;
        for (InvoiceData.Line ln : d.lines) {
            g.gridy = row; g.gridx = 0; items.add(new JLabel(ln.name), g);
            g.gridx = 1; items.add(new JLabel(String.valueOf(ln.qty)), g);
            g.gridx = 2; items.add(new JLabel(nf.format(ln.unit)), g);
            g.gridx = 3; items.add(new JLabel(nf.format(ln.lineTotal)), g);
            row++;
        }

        left.add(items);
        left.add(space(10));

        JPanel totals = new JPanel(new GridBagLayout());
        totals.setOpaque(false);
        GridBagConstraints tgc = new GridBagConstraints();
        tgc.insets = new Insets(2, 2, 2, 2);
        tgc.gridx = 2; tgc.gridy = 0; tgc.anchor = GridBagConstraints.EAST;
        totals.add(bold("Subtotal:"), tgc);
        tgc.gridy = 1; totals.add(bold("Tax (" + (int)(TAX_RATE*100) + "%):"), tgc);
        tgc.gridy = 2; totals.add(bold("Total:"), tgc);

        tgc.gridx = 3; tgc.gridy = 0; totals.add(new JLabel(nf.format(d.subtotal)), tgc);
        tgc.gridy = 1; totals.add(new JLabel(nf.format(d.tax)), tgc);
        JLabel grand = bold(nf.format(d.total));
        tgc.gridy = 2; totals.add(grand, tgc);

        // === Items Table ===
JPanel itemsPanel = new JPanel(new GridLayout(0, 4, 10, 5));
itemsPanel.setOpaque(false);
itemsPanel.add(bold("Item"));
itemsPanel.add(bold("Qty"));
itemsPanel.add(bold("Price"));
itemsPanel.add(bold("Total"));

// ✅ Correct loop to add each invoice line
for (Map.Entry<Product, Integer> entry : cartManager.getItems().entrySet()) {
    Product product = entry.getKey();
    int qty = entry.getValue();
    itemsPanel.add(new JLabel(product.getName()));
    itemsPanel.add(new JLabel(String.valueOf(qty)));
    itemsPanel.add(new JLabel(nf.format(product.getPrice())));
    itemsPanel.add(new JLabel(nf.format(product.getPrice() * qty)));
}


left.add(itemsPanel);
left.add(space(10));

// === Totals ===
left.add(totals);
left.add(space(4));


        // Right: QR
        JPanel right = new JPanel();
        right.setOpaque(false);
        right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));

        right.add(new JLabel("Scan to Pay / Save"));
        right.add(space(6));
        try {
    BufferedImage qrImage = generateQRCodeImage("upi://pay?pa=you@upi&pn=CafeManager&am=" + d.total);
    if (qrImage != null) {
        JLabel qrLabel = new JLabel(new ImageIcon(qrImage));
        right.add(qrLabel);
    }
} catch (Exception ex) {
    ex.printStackTrace();
}


        qrLabel = new JLabel(); // use the global field
        qrLabel.setHorizontalAlignment(SwingConstants.CENTER);
        qrLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        if (d.qrImage != null) {
            qrLabel.setIcon(new ImageIcon(d.qrImage));
        } else {
            qrLabel.setText("(QR unavailable)");
        }
        right.add(qrLabel);

        right.add(space(8));
        if (d.upiLink != null) {
            right.add(new JLabel("<html><div style='width:200px'>UPI Link:<br>" + d.upiLink + "</div></html>"));
        }

        // Footer
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        JLabel note = new JLabel(INVOICE_FOOTER);
        note.setHorizontalAlignment(SwingConstants.CENTER);
        footer.add(note, BorderLayout.CENTER);
        invoicePanel.add(footer, BorderLayout.SOUTH);

        dialog.add(new JScrollPane(invoicePanel), BorderLayout.CENTER);

        // Buttons
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        JButton printBtn = createSecondaryButton("Print");
        printBtn.addActionListener(e -> {
            try {
                // Correct print with PrinterJob
                PrinterJob job = PrinterJob.getPrinterJob();
                job.setJobName("Invoice Print");

                job.setPrintable((graphics, pageFormat, pageIndex) -> {
                    if (pageIndex > 0) {
                        return Printable.NO_SUCH_PAGE;
                    }
                    Graphics2D g2d = (Graphics2D) graphics;
                    g2d.translate(pageFormat.getImageableX(), pageFormat.getImageableY());
                    invoicePanel.printAll(g2d);
                    return Printable.PAGE_EXISTS;
                });

                if (job.printDialog()) {
                    try {
                        job.print();
                    } catch (PrinterException ex) {
                        ex.printStackTrace();
                        JOptionPane.showMessageDialog(this,
                                "Print failed: " + ex.getMessage(),
                                "Error", JOptionPane.ERROR_MESSAGE);
                    }
                }

            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dialog, "Error printing: " + ex.getMessage());
            }
        });

        JButton saveTxtBtn = createSecondaryButton("Save Receipt (.txt)");
        saveTxtBtn.addActionListener(e -> saveInvoiceTextToFile(d));

        JButton savePngBtn = createSecondaryButton("Save as PNG");
        savePngBtn.addActionListener(e -> savePanelAsPNG(invoicePanel, "invoice_" + d.orderId + ".png"));

        JButton copyTotalBtn = createSecondaryButton("Copy Total");
        copyTotalBtn.addActionListener(e -> {
            StringSelection sel = new StringSelection(nf.format(d.total));
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(sel, null);
            JOptionPane.showMessageDialog(dialog, "Total copied to clipboard.");
        });

        JButton copyUPIBtn = createSecondaryButton("Copy UPI Link");
        copyUPIBtn.setEnabled(d.upiLink != null);
        copyUPIBtn.addActionListener(e -> {
            if (d.upiLink != null) {
                StringSelection sel = new StringSelection(d.upiLink);
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(sel, null);
                JOptionPane.showMessageDialog(dialog, "UPI link copied to clipboard.");
            }
        });

        JButton closeBtn = createDangerButton("Close");
        closeBtn.addActionListener(e -> dialog.dispose());

        btns.add(printBtn);
        btns.add(saveTxtBtn);
        btns.add(savePngBtn);
        btns.add(copyTotalBtn);
        btns.add(copyUPIBtn);
        btns.add(closeBtn);

        dialog.add(btns, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    // CHANGED: return type is JLabel (fixes the compile error)
    private static JLabel bold(String s) {
        JLabel l = new JLabel(s);
        l.setFont(l.getFont().deriveFont(Font.BOLD));
        return l;
    }

    private static Component space(int h) {
        return Box.createVerticalStrut(h);
    }

    private void saveInvoiceTextToFile(InvoiceData d) {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Save Invoice");
        fileChooser.setSelectedFile(new File("invoice_" + d.orderId + ".txt"));
        if (fileChooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = fileChooser.getSelectedFile();
            try (java.io.PrintWriter out = new java.io.PrintWriter(file)) {
                out.println(buildInvoiceText(d));
                JOptionPane.showMessageDialog(this, "Invoice saved successfully!");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Error saving file: " + ex.getMessage());
            }
        }
    }

    private String buildInvoiceText(InvoiceData d) {
        StringBuilder sb = new StringBuilder();
        NumberFormat nf = NumberFormat.getCurrencyInstance(CURRENCY_LOCALE);
        SimpleDateFormat df = new SimpleDateFormat("dd-MMM-yyyy HH:mm");

        sb.append(CAFE_NAME).append("\n");
        sb.append(CAFE_ADDRESS).append("\n");
        sb.append("Phone: ").append(CAFE_PHONE);
        if (GSTIN != null && !GSTIN.isEmpty()) sb.append(" | GSTIN: ").append(GSTIN);
        sb.append("\n\n");

        sb.append("Order: ").append(d.orderId).append("\n");
        sb.append("Date : ").append(df.format(d.date)).append("\n");
        sb.append("Cust.: ").append(d.customerName)
          .append("  | Phone: ").append(d.customerPhone).append("\n");
        sb.append("Table: ").append(d.tableNumber)
          .append("  | Payment: ").append(d.paymentMethod).append("\n");
        sb.append("------------------------------------------\n");
        for (InvoiceData.Line ln : d.lines) {
            sb.append(String.format("%-20s %2dx %9s  %9s\n",
                    ln.name, ln.qty, nf.format(ln.unit), nf.format(ln.lineTotal)));
        }
        sb.append("------------------------------------------\n");
        sb.append(String.format("%-25s %12s\n", "Subtotal:", nf.format(d.subtotal)));
        sb.append(String.format("%-25s %12s\n", "Tax (" + (int)(TAX_RATE*100) + "%):", nf.format(d.tax)));
        sb.append(String.format("%-25s %12s\n", "TOTAL:", nf.format(d.total)));
        if (d.upiLink != null) {
            sb.append("\nUPI: ").append(d.upiLink).append("\n");
        }
        sb.append("\n").append(INVOICE_FOOTER).append("\n");
        return sb.toString();
    }

    private void savePanelAsPNG(JPanel panel, String defaultName) {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Save Invoice as PNG");
        fileChooser.setSelectedFile(new File(defaultName));
        fileChooser.setFileFilter(new FileNameExtensionFilter("PNG Image", "png"));
        if (fileChooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File out = fileChooser.getSelectedFile();
            if (!out.getName().toLowerCase().endsWith(".png")) {
                out = new File(out.getParentFile(), out.getName() + ".png");
            }
            try {
                BufferedImage img = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_ARGB);
                Graphics2D g2 = img.createGraphics();
                panel.paint(g2);
                g2.dispose();
                ImageIO.write(img, "png", out);
                JOptionPane.showMessageDialog(this, "PNG saved: " + out.getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Error saving PNG: " + ex.getMessage());
            }
        }
    }

    // -----------------------------
    // Legacy text summary (used in checkout confirmation)
    // -----------------------------
    private String generateOrderSummary() {
        StringBuilder summary = new StringBuilder();
        NumberFormat nf = NumberFormat.getCurrencyInstance(CURRENCY_LOCALE);

        summary.append("---------- ORDER SUMMARY ----------\n");
        for (Map.Entry<Product, Integer> entry : cartManager.getItems().entrySet()) {
            Product p = entry.getKey();
            int qty = entry.getValue();
            summary.append(String.format("%-20s %2d x %s\n",
                    p.getName(), qty, nf.format(p.getPrice())));
        }
        summary.append("----------------------------------\n");
        summary.append(String.format("%-24s %10s\n", "Subtotal:", nf.format(cartManager.getTotal())));
        summary.append(String.format("%-24s %10s\n", "Tax (10%):", nf.format(cartManager.getTax())));
        summary.append(String.format("%-24s %10s\n", "TOTAL:", nf.format(cartManager.getGrandTotal())));

        return summary.toString();
    }
private BufferedImage generateQRCodeImage(String text) {
    try {
        com.google.zxing.qrcode.QRCodeWriter qrCodeWriter = new com.google.zxing.qrcode.QRCodeWriter();
        BitMatrix bitMatrix = qrCodeWriter.encode(text, com.google.zxing.BarcodeFormat.QR_CODE, 150, 150);

        int width = bitMatrix.getWidth();
        int height = bitMatrix.getHeight();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                image.setRGB(x, y, bitMatrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
            }
        }
        return image;
    } catch (Exception e) {
        e.printStackTrace();
        return null;
    }
}

    // -----------------------------
    // Image Utils (with caching and HQ scaling)
    // -----------------------------
    private ImageIcon loadImageIconCached(String imagePath, int w, int h) {
        if (imagePath == null || imagePath.isEmpty()) return null;
        String key = imagePath + "@" + w + "x" + h;
        if (imageCache.containsKey(key)) return imageCache.get(key);

        try {
            File imgFile = new File(imagePath);
            if (!imgFile.exists()) return null;
            BufferedImage img = ImageIO.read(imgFile);
            BufferedImage scaled = scaleImage(img, w, h);
            ImageIcon icon = new ImageIcon(scaled);
            imageCache.put(key, icon);
            return icon;
        } catch (Exception ex) {
            ex.printStackTrace();
            return null;
        }
    }

    private static BufferedImage scaleImage(BufferedImage src, int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.drawImage(src, 0, 0, w, h, null);
        g2.dispose();
        return img;
    }

    // -----------------------------
    // Helpers
    // -----------------------------
    private String getCurrentSearchQuery() {
        String q = searchField.getText().trim();
        return q.isEmpty() ? null : q;
    }

    private String getCurrentCategoryFilter() {
        String cat = (String) categoryCombo.getSelectedItem();
        return "All".equals(cat) ? null : cat;
    }

    // -----------------------------
    // Main
    // -----------------------------
    public static void main(String[] args) {
        try {
            MongoDBUtil.init("mongodb://localhost:27017", "cafe_db");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(null, "Database connection failed: " + ex.getMessage());
        }

        SwingUtilities.invokeLater(() -> new ModernCafeUI().setVisible(true));
    }
}
