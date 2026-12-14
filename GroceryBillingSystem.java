
import java.util.*;
import java.sql.*;
import java.io.*;

// Interface
interface Billable {
    double calculateBill();
}

// Parent class
class Product {
    int id;
    String name;
    double price;
    int stock;

    Product(int id, String name, double price, int stock) {
        this.id = id;
        this.name = name;
        this.price = price;
        this.stock = stock;
    }

    void display() {
        System.out.println(id + "  " + name + "  Rs." + price
                + "  Stock: " + stock);
    }
}

// Child class
class GroceryProduct extends Product {

    GroceryProduct(int id, String name, double price, int stock) {
        super(id, name, price, stock);
    }
}

// Shopping Cart
class ShoppingCart implements Billable {

    ArrayList<Product> cart = new ArrayList<>();
    ArrayList<Integer> quantities = new ArrayList<>();

    void addProduct(Product p, int qty) {

        if (qty <= 0) {
            System.out.println("Invalid quantity!");
            return;
        }

        int alreadyAdded = 0;

        for (int i = 0; i < cart.size(); i++) {
            if (cart.get(i).id == p.id) {
                alreadyAdded += quantities.get(i);
            }
        }

        if (qty > p.stock - alreadyAdded) {
            System.out.println("Insufficient stock!");
            return;
        }

        // Combine quantities if product already exists
        for (int i = 0; i < cart.size(); i++) {
            if (cart.get(i).id == p.id) {
                quantities.set(i, quantities.get(i) + qty);
                System.out.println("Product quantity updated in cart!");
                return;
            }
        }

        cart.add(p);
        quantities.add(qty);

        System.out.println("Product added successfully!");
    }

    public double calculateBill() {

        double total = 0;

        for (int i = 0; i < cart.size(); i++) {
            total += cart.get(i).price * quantities.get(i);
        }

        return total;
    }

    // Save bill into a text file
    void saveBillToFile(int orderId, double total)
            throws IOException {

        String fileName = "Bill_" + orderId + ".txt";

        try (BufferedWriter writer =
                     new BufferedWriter(new FileWriter(fileName))) {

            writer.write("===== GROCERY BILL =====");
            writer.newLine();

            writer.write("Order ID: " + orderId);
            writer.newLine();
            writer.newLine();

            for (int i = 0; i < cart.size(); i++) {

                Product p = cart.get(i);
                int qty = quantities.get(i);

                writer.write(p.name + " x " + qty
                        + " = Rs." + (p.price * qty));

                writer.newLine();
            }

            writer.newLine();
            writer.write("------------------------");
            writer.newLine();

            writer.write("Total: Rs." + total);
            writer.newLine();

            writer.write("Thank you for shopping!");
        }
    }

    void generateBill(Connection con) throws SQLException {

        if (cart.isEmpty()) {
            System.out.println("Cart is empty!");
            return;
        }

        double total = calculateBill();
        int orderId = 0;

        con.setAutoCommit(false);

        try {

            // Save order
            String orderSQL =
                    "INSERT INTO orders (total_amount) VALUES (?)";

            try (PreparedStatement ps =
                         con.prepareStatement(orderSQL,
                                 Statement.RETURN_GENERATED_KEYS)) {

                ps.setDouble(1, total);
                ps.executeUpdate();

                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        orderId = rs.getInt(1);
                    }
                }
            }

            // Save order details and update stock
            for (int i = 0; i < cart.size(); i++) {

                Product p = cart.get(i);
                int qty = quantities.get(i);

                String stockSQL =
                        "UPDATE products SET stock = stock - ? "
                        + "WHERE product_id = ? AND stock >= ?";

                try (PreparedStatement ps =
                             con.prepareStatement(stockSQL)) {

                    ps.setInt(1, qty);
                    ps.setInt(2, p.id);
                    ps.setInt(3, qty);

                    if (ps.executeUpdate() == 0) {
                        throw new SQLException(
                                "Insufficient stock for " + p.name);
                    }
                }

                String detailSQL =
                        "INSERT INTO order_details "
                        + "(order_id, product_id, quantity, price) "
                        + "VALUES (?, ?, ?, ?)";

                try (PreparedStatement ps =
                             con.prepareStatement(detailSQL)) {

                    ps.setInt(1, orderId);
                    ps.setInt(2, p.id);
                    ps.setInt(3, qty);
                    ps.setDouble(4, p.price);

                    ps.executeUpdate();
                }
            }

            con.commit();

            // Print bill only after successful database save
            System.out.println("\n===== GROCERY BILL =====");
            System.out.println("Order ID: " + orderId);

            for (int i = 0; i < cart.size(); i++) {

                Product p = cart.get(i);
                int qty = quantities.get(i);

                System.out.println(p.name + " x " + qty
                        + " = Rs." + (p.price * qty));
            }

            System.out.println("------------------------");
            System.out.println("Total: Rs." + total);
            System.out.println("Bill saved successfully in database!");

            // Save the same bill into a text file
            try {
                saveBillToFile(orderId, total);

                System.out.println("Bill also saved in file: Bill_"
                        + orderId + ".txt");

            } catch (IOException e) {
                System.out.println("Database bill saved, but file "
                        + "could not be created: " + e.getMessage());
            }

            cart.clear();
            quantities.clear();

        } catch (SQLException e) {

            con.rollback();
            throw e;

        } finally {
            con.setAutoCommit(true);
        }
    }
}

// Main class
public class GroceryBillingSystem {

    // Connect to MySQL
    static Connection getConnection() throws SQLException {

        return DriverManager.getConnection(
                "jdbc:mysql://localhost:3306/grocerydb",
                "root",
                ""
        );
    }

    // Display products from database
    static void displayProducts(Connection con) throws SQLException {

        String sql = "SELECT * FROM products";

        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {

            System.out.println("\n===== AVAILABLE PRODUCTS =====");

            while (rs.next()) {

                Product p = new GroceryProduct(
                        rs.getInt("product_id"),
                        rs.getString("name"),
                        rs.getDouble("price"),
                        rs.getInt("stock")
                );

                p.display();
            }
        }
    }

    // Search product using ID
    static Product searchProduct(Connection con, int id)
            throws SQLException {

        String sql = "SELECT * FROM products WHERE product_id = ?";

        try (PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setInt(1, id);

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {

                    return new GroceryProduct(
                            rs.getInt("product_id"),
                            rs.getString("name"),
                            rs.getDouble("price"),
                            rs.getInt("stock")
                    );
                }
            }
        }

        return null;
    }

    // Read integer input safely
    static int readInt(Scanner sc) {

        while (true) {

            try {
                return Integer.parseInt(sc.nextLine());

            } catch (NumberFormatException e) {
                System.out.print("Please enter a valid number: ");
            }
        }
    }

    public static void main(String[] args) {

        try (Connection con = getConnection();
             Scanner sc = new Scanner(System.in)) {

            System.out.println("Database connected successfully!");

            ShoppingCart cart = new ShoppingCart();

            int choice;

            do {

                System.out.println("\n===== GROCERY BILLING SYSTEM =====");
                System.out.println("1. Display Products");
                System.out.println("2. Add Product to Cart");
                System.out.println("3. Generate Bill");
                System.out.println("4. Search Product");
                System.out.println("5. Exit");

                System.out.print("Enter choice: ");
                choice = readInt(sc);

                try {

                    switch (choice) {

                        case 1:
                            displayProducts(con);
                            break;

                        case 2:

                            System.out.print("Enter Product ID: ");
                            int id = readInt(sc);

                            Product selected = searchProduct(con, id);

                            if (selected == null) {
                                System.out.println("Product not found!");
                            } else {

                                System.out.println("Product: "
                                        + selected.name);
                                System.out.println("Price: Rs."
                                        + selected.price);
                                System.out.println("Available Stock: "
                                        + selected.stock);

                                System.out.print("Enter Quantity: ");
                                int qty = readInt(sc);

                                cart.addProduct(selected, qty);
                            }
                            break;

                        case 3:
                            cart.generateBill(con);
                            break;

                        case 4:

                            System.out.print("Enter Product ID: ");
                            int searchId = readInt(sc);

                            Product found = searchProduct(con, searchId);

                            if (found == null) {
                                System.out.println("Product not found!");
                            } else {
                                found.display();
                            }
                            break;

                        case 5:
                            System.out.println("Thank you for shopping!");
                            break;

                        default:
                            System.out.println("Invalid choice!");
                    }

                } catch (SQLException e) {
                    System.out.println("Database operation failed: "
                            + e.getMessage());
                }

            } while (choice != 5);

        } catch (SQLException e) {
            System.out.println("Database connection failed: "
                    + e.getMessage());
        }
    }
}
