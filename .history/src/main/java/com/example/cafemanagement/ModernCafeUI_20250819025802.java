package com.example.cafemanagement;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.ItemEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.text.NumberFormat;
import java.util.List;
import java.util.*;
import java.util.regex.Pattern;
import javax.swing.border.LineBorder;


/**
 * ModernCafeUI (Improved)
 * - Dark/Light mode toggle (FlatLaf)
 * - Clear Cart button
 * - Consistent small button styling for +/-/remove
 * - Cached, high-quality image scaling
 * - Centralized constants (TAX_RATE, MAX_TABLES, LOCALE)
 * - Robust null/error handling on DAO operations
 * - Checkout form validation (basic name/phone)
 * - Single invoice dialog builder
 * - Table number display kept in sync after checkout
 */
public class ModernCafeUI extends JFrame {
    // ---- Constants ----
    private static final double TAX_RATE = 0.10;           // 10% tax
    private static final int MAX_TABLES = 50;              // allow more tables for scalability
    private static final Locale CURRENCY_LOCALE = new Locale("en", "IN");
    private JPanel analyticsPanel;
private JLabel revenueLabel, ordersLabel, avgOrderLabel;
private JPanel chartPanel;

private double totalRevenue = 0.0;
private int totalOrders = 0;
private final Map<String, Double> dailyEarnings = new LinkedHashMap<>();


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

    // ---- Caching ----
    private final Map<String, ImageIcon> imageCache = new HashMap<>(); // key: path@WxH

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
        add(createAnalyticsPanel(), BorderLayout.SOUTH);


        reloadProducts(null, null);
        refreshCartUI();
    }

    // -----------------------------
    // Top Bar
    // -----------------------------
    private JComponent createTopBar() {
        JPanel top = new JPanel(new BorderLayout(10, 10));
        top.setBorder(new EmptyBorder(8, 8, 8, 8));

        headerTitle = new JLabel("☕ Cafe Manager");
        headerTitle.setFont(new Font("SansSerif", Font.BOLD, 26));
        headerTitle.setForeground(Color.BLACK);
        headerTitle.setOpaque(true);
        top.add(headerTitle, BorderLayout.WEST);

        JPanel center = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        searchField = new JTextField(30);
        searchField.setToolTipText("Search products...");
        JButton searchBtn = createPrimaryButton("Search");
        searchBtn.addActionListener(e -> onSearch());
        center.add(searchField);
        center.add(searchBtn);

        categoryCombo = new JComboBox<>(new String[]{"All", "Coffee", "Snacks", "Dessert", "Beverage"});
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
        checkoutBtn.addActionListener(e -> showCheckoutDialog());

        buttons.add(clearCartBtn);
        buttons.add(checkoutBtn);

        footerPanel.add(totalLabel, BorderLayout.CENTER);
        footerPanel.add(buttons, BorderLayout.SOUTH);
        cart.add(footerPanel, BorderLayout.SOUTH);

        return cart;
    }
   // -----------------------------
// Compact, beautified analytics panel
// -----------------------------
private JComponent createAnalyticsPanel() {
    analyticsPanel = new JPanel(new BorderLayout(5, 5));
    analyticsPanel.setBorder(new EmptyBorder(8, 8, 8, 8));
    analyticsPanel.setBackground(new Color(245, 247, 250)); // light gray-blue

    // Header
    JLabel header = new JLabel("📊 Analytics");
    header.setFont(new Font("SansSerif", Font.BOLD, 14));
    header.setForeground(new Color(60, 60, 60));
    analyticsPanel.add(header, BorderLayout.NORTH);

    // ---- Metrics in small rounded cards ----
    JPanel metricsPanel = new JPanel(new GridLayout(1, 3, 8, 0));
    metricsPanel.setOpaque(false);

    revenueLabel = createMetricCard("Revenue", "₹0.00", new Color(0, 180, 100));
    ordersLabel = createMetricCard("Orders", "0", new Color(70, 130, 180));
    avgOrderLabel = createMetricCard("Avg Order", "₹0.00", new Color(200, 60, 80));

    metricsPanel.add(revenueLabel.getParent());
    metricsPanel.add(ordersLabel.getParent());
    metricsPanel.add(avgOrderLabel.getParent());

    analyticsPanel.add(metricsPanel, BorderLayout.CENTER);

    // ---- Mini chart (shorter height, gradient bars) ----
    chartPanel = new JPanel() {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            if (dailyEarnings.isEmpty()) {
                g2.setColor(Color.GRAY);
                g2.drawString("No data yet...", 10, getHeight() / 2);
                return;
            }

            int w = getWidth() - 20;
            int h = getHeight() - 30;
            int baseY = getHeight() - 15;

            double max = dailyEarnings.values().stream().mapToDouble(Double::doubleValue).max().orElse(1.0);
            int barWidth = Math.max(25, w / dailyEarnings.size());

            int i = 0;
            for (Map.Entry<String, Double> entry : dailyEarnings.entrySet()) {
                int barHeight = (int) ((entry.getValue() / max) * (h - 20));

                GradientPaint gp = new GradientPaint(0, baseY - barHeight, new Color(100, 149, 237),
                                                     0, baseY, new Color(65, 105, 225));
                g2.setPaint(gp);
                g2.fillRoundRect(10 + i * barWidth, baseY - barHeight, barWidth - 6, barHeight, 8, 8);

                g2.setColor(Color.DARK_GRAY);
                g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
                g2.drawString(entry.getKey(), 10 + i * barWidth, baseY + 12);
                i++;
            }
        }
    };
    chartPanel.setPreferredSize(new Dimension(0, 120)); // much shorter
    chartPanel.setBackground(new Color(245, 247, 250));
    analyticsPanel.add(chartPanel, BorderLayout.SOUTH);

    return analyticsPanel;
}

// -----------------------------
// Small helper: create metric "card"
// -----------------------------
private JLabel createMetricCard(String title, String value, Color color) {
    JPanel card = new JPanel(new BorderLayout());
    card.setBorder(BorderFactory.createCompoundBorder(
            new LineBorder(new Color(220, 220, 220), 1, true),
            new EmptyBorder(6, 8, 6, 8)
    ));
    card.setBackground(Color.WHITE);
    card.setOpaque(true);

    JLabel titleLabel = new JLabel(title);
    titleLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
    titleLabel.setForeground(new Color(100, 100, 100));

    JLabel valueLabel = new JLabel(value);
    valueLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
    valueLabel.setForeground(color);

    card.add(titleLabel, BorderLayout.NORTH);
    card.add(valueLabel, BorderLayout.CENTER);

    return valueLabel; // return reference, parent is the card
}
private void updateAnalytics(double orderValue) {
    totalRevenue += orderValue;
    totalOrders++;
    double avg = totalRevenue / totalOrders;

    revenueLabel.setText("Revenue: " + NumberFormat.getCurrencyInstance(CURRENCY_LOCALE).format(totalRevenue));
    ordersLabel.setText("Orders: " + totalOrders);
    avgOrderLabel.setText("Avg Order: " + NumberFormat.getCurrencyInstance(CURRENCY_LOCALE).format(avg));

    String today = java.time.LocalDate.now().toString();
    dailyEarnings.put(today, dailyEarnings.getOrDefault(today, 0.0) + orderValue);

    chartPanel.repaint();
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

        for (Product p : list) {
            if (q != null && !p.getName().toLowerCase().contains(q.toLowerCase())) continue;
            if (category != null && !category.equalsIgnoreCase(p.getCategory())) continue;
            productsGrid.add(createProductCard(p));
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
                        "<b>Total:</b> %s</html>",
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

            cartManager.setCustomerInfo(
                    nameField.getText().trim(),
                    phoneField.getText().trim(),
                    (String) paymentCombo.getSelectedItem(),
                    (int) tableSpinner.getValue()
            );

            String invoice = cartManager.generateInvoice();
            showInvoiceDialog(invoice);

            // Update table label from cartManager if possible; fallback to spinner value
            try {
                tableLabel.setText("Table: " + (int) tableSpinner.getValue());
            } catch (Exception ignored) {}
             updateAnalytics(cartManager.getGrandTotal());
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

        // Basic Indian phone validation (10 digits). Adjust as needed.
        if (!Pattern.matches("\\d{10}", p)) {
            JOptionPane.showMessageDialog(this, "Enter a valid 10-digit phone number.");
            return false;
        }
        return true;
    }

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

    private void showInvoiceDialog(String invoiceText) {
    // ✅ Add shop details
    String shopHeader =
        "********** CLASSIC CAFE **********\n" +
        "Potheri Road, Near SRM KTR\n" +
        "Phone: +91 98765 43210\n" +
        "GSTIN: 29ABCDE1234F1Z5\n" +
        "----------------------------------\n";

    String finalInvoiceText = shopHeader + invoiceText;

    // Create dialog
    JDialog invoiceDialog = new JDialog(this, "Invoice", true);
    invoiceDialog.setSize(520, 780);
    invoiceDialog.setLocationRelativeTo(this);

    // Invoice text area
    JTextArea invoiceArea = new JTextArea(finalInvoiceText);
    invoiceArea.setEditable(false);
    invoiceArea.setFont(new Font(Font.MONOSPACED, Font.BOLD, 14));
    invoiceArea.setBackground(new Color(240, 240, 240));
    invoiceArea.setBorder(new EmptyBorder(20, 20, 20, 20));

    // ✅ Fake QR Panel
    JPanel qrPanel = new JPanel() {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            int size = 120;         // QR size
            int cells = 20;         // number of squares per row
            int cellSize = size / cells;
            Random rand = new Random();

            for (int x = 0; x < cells; x++) {
                for (int y = 0; y < cells; y++) {
                    if (rand.nextBoolean()) {
                        g.setColor(Color.BLACK);
                    } else {
                        g.setColor(Color.WHITE);
                    }
                    g.fillRect(x * cellSize, y * cellSize, cellSize, cellSize);
                }
            }
            g.setColor(Color.BLACK);
            g.drawRect(0, 0, size, size); // border
        }
    };
    qrPanel.setPreferredSize(new Dimension(130, 130));

    // Buttons
    JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
    buttonPanel.setBorder(new EmptyBorder(10, 10, 10, 10));

    JButton printBtn = createSecondaryButton("Print Receipt");
    printBtn.addActionListener(e -> {
        try {
            invoiceArea.print();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(invoiceDialog, "Error printing: " + ex.getMessage());
        }
    });

    JButton saveBtn = createSecondaryButton("Save Receipt");
    saveBtn.addActionListener(e -> saveInvoiceToFile(finalInvoiceText));

    JButton closeBtn = createDangerButton("Close");
    closeBtn.addActionListener(e -> invoiceDialog.dispose());

    buttonPanel.add(printBtn);
    buttonPanel.add(saveBtn);
    buttonPanel.add(closeBtn);

    // ✅ Layout
    JPanel centerPanel = new JPanel(new BorderLayout());
    centerPanel.add(new JScrollPane(invoiceArea), BorderLayout.CENTER);
    centerPanel.add(qrPanel, BorderLayout.SOUTH);

    invoiceDialog.add(centerPanel, BorderLayout.CENTER);
    invoiceDialog.add(buttonPanel, BorderLayout.SOUTH);
    invoiceDialog.setVisible(true);
}
private void saveInvoiceToFile(String invoiceText) {
    JFileChooser fileChooser = new JFileChooser();
    fileChooser.setDialogTitle("Save Invoice");
    fileChooser.setSelectedFile(new File("invoice_" + System.currentTimeMillis() + ".txt"));

    if (fileChooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
        File file = fileChooser.getSelectedFile();
        try (java.io.PrintWriter out = new java.io.PrintWriter(file)) {
            out.println(invoiceText);
            JOptionPane.showMessageDialog(this, "Invoice saved successfully!");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error saving file: " + ex.getMessage());
        }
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
