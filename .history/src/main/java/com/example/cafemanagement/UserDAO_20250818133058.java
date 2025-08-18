package com.example.cafemanagement;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.mindrot.jbcrypt.BCrypt;

public class UserDAO {
    private final MongoCollection<Document> userCollection;

    public UserDAO() {
        MongoDatabase db = MongoDBUtil.getDatabase();
        this.userCollection = db.getCollection("users");
    }

    // Find a user by username
    public User findByUsername(String username) {
        Document doc = userCollection.find(new Document("username", username)).first();
        if (doc == null) return null;
        return new User(
                doc.getString("username"),
                doc.getString("passwordHash"),
                doc.getString("role")
        );
    }

    // Insert a new user (password will be hashed)
    public void insertUser(String username, String plainPassword, String role) {
        String hash = BCrypt.hashpw(plainPassword, BCrypt.gensalt());
        Document doc = new Document("username", username)
                .append("passwordHash", hash)
                .append("role", role);
        userCollection.insertOne(doc);
    }

    // Validate login attempt
    public boolean validateLogin(String username, String plainPassword) {
        User user = findByUsername(username);
        if (user == null) return false;
        return BCrypt.checkpw(plainPassword, user.getPasswordHash());
    }
}
