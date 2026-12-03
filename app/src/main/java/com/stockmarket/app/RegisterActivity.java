package com.stockmarket.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.stockmarket.app.auth.AuthApi;
import com.stockmarket.app.auth.SessionManager;

public class RegisterActivity extends AppCompatActivity {

    private EditText etRegFullName;
    private EditText etRegUsername;
    private EditText etRegEmail;
    private EditText etRegPassword;
    private Button btnRegister;
    private TextView tvGoToLogin;

    private AuthApi authApi;
    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        authApi = new AuthApi(this);
        sessionManager = new SessionManager(this);

        etRegFullName = findViewById(R.id.etRegFullName);
        etRegUsername = findViewById(R.id.etRegUsername);
        etRegEmail = findViewById(R.id.etRegEmail);
        etRegPassword = findViewById(R.id.etRegPassword);
        btnRegister = findViewById(R.id.btnRegister);
        tvGoToLogin = findViewById(R.id.tvGoToLogin);

        btnRegister.setOnClickListener(v -> handleRegister());
        tvGoToLogin.setOnClickListener(v -> finish());
    }

    private void handleRegister() {
        String fullName = etRegFullName.getText().toString().trim();
        String username = etRegUsername.getText().toString().trim();
        String email = etRegEmail.getText().toString().trim();
        String password = etRegPassword.getText().toString().trim();

        if (username.isEmpty() || email.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Please fill username, email and password", Toast.LENGTH_SHORT).show();
            return;
        }
        if (fullName.isEmpty()) {
            fullName = username;
        }

        btnRegister.setEnabled(false);
        authApi.register(fullName, username, email, password, new AuthApi.Callback<AuthApi.AuthResult>() {
            @Override
            public void onResult(AuthApi.AuthResult result) {
                btnRegister.setEnabled(true);
                sessionManager.createSession(result.user, result.token);
                Toast.makeText(RegisterActivity.this,
                        "Account created! Welcome, " + result.user.getFullName(), Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(RegisterActivity.this, MainActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            }

            @Override
            public void onError(int status, String message) {
                btnRegister.setEnabled(true);
                Toast.makeText(RegisterActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }
}
