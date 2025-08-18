package com.example.cafemanagement;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.text.NumberFormat;
import java.util.List;
import java.util.*;
import java.util.stream.Collectors;

/**
 * ModernCafeUI – Upgraded with:
 * - Hover effects on product cards
 * - Rounded corners, shadows
 * - Category badges
 * - Icon-based buttons
 * - Dark mode improvements
 * - Live search filtering
 * - Order summary with thumbnails
 * - Quantity selector before adding
 * - Responsive WrapLayout
 */
public class ModernCafeUI extends JFrame {
    private JTextField searchField;
    private JComboBox<String> categoryFilter;
    private JPanel productsPanel;
    private JPanel orderSummaryPanel;
    private JLabel subtotalLabel, taxLabel, totalLabel;
    private CartManager cartManager;
    private ProductDAO productDAO;
    private boolean darkMode = false;
    private NumberFormat nf = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));

    public ModernCafeUI(User user) {
        super("☕ Cafe Manager");

        // Setup DAO & Cart
        this.productDAO = new ProductDAO();
        this.cartManager = new CartManager();

        // Theme
        try {
            UIManager.setLookAndFeel(new FlatLightLaf());
        } catch (Exception e) {
            e.printStackTrace();
        }

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1200, 750);
        setLocationRelativeTo(null);

        // Layout
        setLayout(new BorderLayout(10, 10));

        // Top bar
        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        topBar.setBorder(new EmptyBorder(10, 10, 10, 10));

        JLabel logo = new JLabel(new ImageIcon(new ImageIcon("cafe.png")
                .getImage().getScaledInstance(28, 28, Image.SCALE_SMOOTH)));
        topBar.add(logo);

        searchField = new JTextField(30);
        topBar.add(searchField);

        JButton searchBtn = new JButton("🔍 Search");
        topBar.add(searchBtn);

        topBar.add(new JLabel("Category:"));
        categoryFilter = new JComboBox<>(new String[]{"All", "Coffee", "Snacks", "Dessert"});
        topBar.add(categoryFilter);

        JButton darkModeBtn = new JButton("🌙 Dark Mode");
        darkModeBtn.addActionListener(e -> toggleDarkMode());
        topBar.add(darkModeBtn);

        JButton refreshBtn = new JButton("⟳ Refresh");
        refreshBtn.addActionListener(e -> refreshProducts());
        topBar.add(refreshBtn);

        JButton addBtn = new JButton("+ Add Product");
        addBtn.addActionListener(e -> showAddProductDialog());
        topBar.add(addBtn);

        add(topBar, BorderLayout.NORTH);

        // Center products area
        productsPanel = new JPanel(new WrapLayout(FlowLayout.LEFT, 20, 20));
        JScrollPane scrollPane = new JScrollPane(productsPanel);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        add(scrollPane, BorderLayout.CENTER);

        // Right order summary
        orderSummaryPanel = new JPanel();
        orderSummaryPanel.setLayout(new BorderLayout(10, 10));
        orderSummaryPanel.setPreferredSize(new Dimension(350, 0));
        orderSummaryPanel.setBorder(BorderFactory.createTitledBorder("🛒 Order Summary"));

        JPanel cartItemsPanel = new JPanel();
        cartItemsPanel.setLayout(new BoxLayout(cartItemsPanel, BoxLayout.Y_AXIS));
        JScrollPane cartScroll = new JScrollPane(cartItemsPanel);
        orderSummaryPanel.add(cartScroll, BorderLayout.CENTER);

        JPanel summaryBottom = new JPanel(new GridLayout(4, 1, 5, 5));
        subtotalLabel = new JLabel("Subtotal: ₹0.00");
        taxLabel = new JLabel("Tax (10%): ₹0.00");
        totalLabel = new JLabel("Total: ₹0.00");
        summaryBottom.add(subtotalLabel);
        summaryBottom.add(taxLabel);
        summaryBottom.add(totalLabel);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton clearBtn = new JButton("Clear Cart");
        clearBtn.setBackground(Color.RED);
        clearBtn.setForeground(Color.WHITE);
        clearBtn.addActionListener(e -> {
            cartManager.clear();
            updateCartSummary();
        });
        JButton checkoutBtn = new JButton("Proceed to Checkout");
        checkoutBtn.setBackground(Color.GREEN.darker());
        checkoutBtn.setForeground(Color.WHITE);
        checkoutBtn.addActionListener(e -> proceedToCheckout());
        btnPanel.add(clearBtn);
        btnPanel.add(checkoutBtn);

        JPanel bottomWrapper = new JPanel(new BorderLayout());
        bottomWrapper.add(summaryBottom, BorderLayout.CENTER);
        bottomWrapper.add(btnPanel, BorderLayout.SOUTH);

        orderSummaryPanel.add(bottomWrapper, BorderLayout.SOUTH);
        add(orderSummaryPanel, BorderLayout.EAST);

        // Listeners
        searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { filterProducts(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { filterProducts(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { filterProducts(); }
        });

        categoryFilter.addActionListener(e -> filterProducts());
        searchBtn.addActionListener(e -> filterProducts());

        // Load products
        refreshProducts();
    }

    /** Toggle dark/light theme */
    private void toggleDarkMode() {
        try {
            if (darkMode) {
                UIManager.setLookAndFeel(new FlatLightLaf());
                darkMode = false;
            } else {
                UIManager.setLookAndFeel(new FlatDarkLaf());
                darkMode = true;
            }
            SwingUtilities.updateComponentTreeUI(this);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** Refresh product list */
    private void refreshProducts() {
        productsPanel.removeAll();
        List<Product> products = productDAO.getAllProducts();
        for (Product p : products) {
            productsPanel.add(createProductCard(p));
        }
        productsPanel.revalidate();
        productsPanel.repaint();
    }

    /** Filter products by search + category */
    private void filterProducts() {
        String query = searchField.getText().toLowerCase();
        String category = (String) categoryFilter.getSelectedItem();

        productsPanel.removeAll();
        List<Product> products = productDAO.getAllProducts().stream()
                .filter(p -> (category.equals("All") || p.getCategory().equalsIgnoreCase(category)))
                .filter(p -> p.getName().toLowerCase().contains(query))
                .collect(Collectors.toList());

        for (Product p : products) {
            productsPanel.add(createProductCard(p));
        }
        productsPanel.revalidate();
        productsPanel.repaint();
    }

    /** Product card with hover effect, icons, badges */
    private JPanel createProductCard(Product product) {
        JPanel card = new JPanel(new BorderLayout(5, 5));
        card.setPreferredSize(new Dimension(200, 260));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Color.LIGHT_GRAY, 1, true),
                new EmptyBorder(5, 5, 5, 5)
        ));
        card.setBackground(Color.WHITE);

        // Hover effect
        card.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                card.setBorder(BorderFactory.createLineBorder(Color.BLUE, 2, true));
            }
            public void mouseExited(MouseEvent e) {
                card.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(Color.LIGHT_GRAY, 1, true),
                        new EmptyBorder(5, 5, 5, 5)
                ));
            }
        });

        // Image
        try {
            BufferedImage img = ImageIO.read(new File(product.getImagePath()));
            JLabel pic = new JLabel(new ImageIcon(img.getScaledInstance(200, 120, Image.SCALE_SMOOTH)));
            card.add(pic, BorderLayout.NORTH);
        } catch (Exception e) {
            card.add(new JLabel("[No Image]", SwingConstants.CENTER), BorderLayout.NORTH);
        }

        // Info
        JPanel infoPanel = new JPanel(new GridLayout(3, 1));
        infoPanel.add(new JLabel(product.getName(), SwingConstants.LEFT));

        JLabel price = new JLabel(nf.format(product.getPrice()), SwingConstants.LEFT);
        price.setForeground(new Color(0, 128, 0));
        infoPanel.add(price);

        JLabel categoryBadge = new JLabel(product.getCategory(), SwingConstants.RIGHT);
        categoryBadge.setOpaque(true);
        categoryBadge.setBackground(new Color(220, 220, 220));
        categoryBadge.setBorder(new EmptyBorder(2, 6, 2, 6));
        infoPanel.add(categoryBadge);

        card.add(infoPanel, BorderLayout.CENTER);

        // Buttons + quantity
        JPanel actionPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 5));

        JSpinner qtySpinner = new JSpinner(new SpinnerNumberModel(1, 1, 20, 1));
        actionPanel.add(qtySpinner);

        JButton addBtn = new JButton("➕");
        addBtn.addActionListener(e -> {
            int qty = (int) qtySpinner.getValue();
            cartManager.addItem(product, qty);
            updateCartSummary();
        });

        JButton editBtn = new JButton("✏️");
        editBtn.addActionListener(e -> showEditProductDialog(product));

        JButton deleteBtn = new JButton("🗑️");
        deleteBtn.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(this, "Delete " + product.getName() + "?",
                    "Confirm", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                productDAO.deleteProduct(product.getId());
                refreshProducts();
            }
        });

        actionPanel.add(addBtn);
        actionPanel.add(editBtn);
        actionPanel.add(deleteBtn);

        card.add(actionPanel, BorderLayout.SOUTH);

        return card;
    }

    /** Update cart summary */
    private void updateCartSummary() {
        JPanel cartItemsPanel = new JPanel();
        cartItemsPanel.setLayout(new BoxLayout(cartItemsPanel, BoxLayout.Y_AXIS));

        for (Map.Entry<Product, Integer> entry : cartManager.getItems().entrySet()) {
            Product product = entry.getKey();
            int qty = entry.getValue();

            JPanel row = new JPanel(new BorderLayout());
            row.setBorder(new EmptyBorder(5, 5, 5, 5));

            try {
                BufferedImage img = ImageIO.read(new File(product.getImagePath()));
                JLabel pic = new JLabel(new ImageIcon(img.getScaledInstance(40, 40, Image.SCALE_SMOOTH)));
                row.add(pic, BorderLayout.WEST);
            } catch (Exception e) {
                row.add(new JLabel("❓"), BorderLayout.WEST);
            }

            JPanel textPanel = new JPanel(new GridLayout(2, 1));
            textPanel.add(new JLabel(product.getName() + " x" + qty));
            textPanel.add(new JLabel(nf.format(product.getPrice() * qty)));
            row.add(textPanel, BorderLayout.CENTER);

            JButton removeBtn = new JButton("❌");
            removeBtn.addActionListener(ev -> {
                cartManager.removeItem(product);
                updateCartSummary();
            });
            row.add(removeBtn, BorderLayout.EAST);

            cartItemsPanel.add(row);
        }

        JScrollPane cartScroll = new JScrollPane(cartItemsPanel);
        orderSummaryPanel.removeAll();
        orderSummaryPanel.add(cartScroll, BorderLayout.CENTER);

        // Totals
        double subtotal = cartManager.getItems().entrySet().stream()
                .mapToDouble(e -> e.getKey().getPrice() * e.getValue()).sum();
        double tax = subtotal * 0.1;
        double total = subtotal + tax;

        subtotalLabel.setText("Subtotal: " + nf.format(subtotal));
        taxLabel.setText("Tax (10%): " + nf.format(tax));
        totalLabel.setText("Total: " + nf.format(total));

        JPanel summaryBottom = new JPanel(new GridLayout(4, 1, 5, 5));
        summaryBottom.add(subtotalLabel);
        summaryBottom.add(taxLabel);
        summaryBottom.add(totalLabel);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton clearBtn = new JButton("Clear Cart");
        clearBtn.setBackground(Color.RED);
        clearBtn.setForeground(Color.WHITE);
        clearBtn.addActionListener(e -> {
            cartManager.clear();
            updateCartSummary();
        });
        JButton checkoutBtn = new JButton("Proceed to Checkout");
        checkoutBtn.setBackground(Color.GREEN.darker());
        checkoutBtn.setForeground(Color.WHITE);
        checkoutBtn.addActionListener(e -> proceedToCheckout());
        btnPanel.add(clearBtn);
        btnPanel.add(checkoutBtn);

        JPanel bottomWrapper = new JPanel(new BorderLayout());
        bottomWrapper.add(summaryBottom, BorderLayout.CENTER);
        bottomWrapper.add(btnPanel, BorderLayout.SOUTH);

        orderSummaryPanel.add(bottomWrapper, BorderLayout.SOUTH);

        orderSummaryPanel.revalidate();
        orderSummaryPanel.repaint();
    }

    /** Checkout simulation */
    private void proceedToCheckout() {
        JOptionPane.showMessageDialog(this,
                "Checkout complete! Total: " + totalLabel.getText(),
                "Checkout", JOptionPane.INFORMATION_MESSAGE);
        cartManager.clear();
        updateCartSummary();
    }

    /** Add product */
    private void showAddProductDialog() {
        ProductFormDialog dialog = new ProductFormDialog(this);
        dialog.setVisible(true);
        if (dialog.isSaved()) {
            productDAO.addProduct(dialog.getProduct());
            refreshProducts();
        }
    }

    /** Edit product */
    private void showEditProductDialog(Product product) {
        ProductEditDialog dialog = new ProductEditDialog(this, product);
        dialog.setVisible(true);
        if (dialog.isSaved()) {
            productDAO.updateProduct(dialog.getProduct());
            refreshProducts();
        }
    }
}
