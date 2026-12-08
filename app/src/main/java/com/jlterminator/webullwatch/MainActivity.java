package com.jlterminator.webullwatch;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Webull Watch app — main screen.
 * Shows equity positions (long/short), balance, P/L.
 * Tap a position → detail screen with close button.
 * Physical rotating crown/bezel scrolls the list.
 */
public class MainActivity extends Activity {

    private static final String POSITIONS_URL = "https://strivetechies.com/webull/positions";
    private static final String CLOSE_URL = "https://strivetechies.com/webull/close";

    private TextView titleText;
    private TextView balanceText;
    private LinearLayout positionsContainer;
    private Button refreshButton;
    private ScrollView scrollView;

    private ExecutorService executor;
    private Handler handler;

    private List<JSONObject> currentPositions = new ArrayList<>();
    private boolean showingDetail = false;

    // Physical rotary input handling
    private float verticalScrollFactor = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        executor = Executors.newSingleThreadExecutor();
        handler = new Handler(Looper.getMainLooper());

        // Build layout programmatically
        titleText = new TextView(this);
        titleText.setTextSize(13);
        titleText.setGravity(Gravity.CENTER);
        titleText.setPadding(40, 25, 40, 5);
        titleText.setTextColor(0xFFFFFFFF);

        balanceText = new TextView(this);
        balanceText.setTextSize(11);
        balanceText.setGravity(Gravity.CENTER);
        balanceText.setPadding(40, 5, 40, 10);
        balanceText.setTextColor(0xFFCCCCCC);

        positionsContainer = new LinearLayout(this);
        positionsContainer.setOrientation(LinearLayout.VERTICAL);
        positionsContainer.setPadding(30, 5, 30, 10);

        refreshButton = new Button(this);
        refreshButton.setText("REFRESH");
        refreshButton.setTextSize(12);
        refreshButton.setGravity(Gravity.CENTER);
        refreshButton.setPadding(20, 8, 20, 15);
        refreshButton.setOnClickListener(v -> loadPositions());

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setPadding(50, 15, 50, 15);
        layout.addView(titleText);
        layout.addView(balanceText);
        layout.addView(positionsContainer);
        layout.addView(refreshButton);

        scrollView = new ScrollView(this) {
            @Override
            public boolean onGenericMotionEvent(MotionEvent event) {
                // Handle rotary crown / bezel rotation
                if (event.getAction() == MotionEvent.ACTION_SCROLL) {
                    float delta = -event.getAxisValue(MotionEvent.AXIS_SCROLL);
                    float scrollFactor = ViewConfiguration.get(getContext()).getScaledVerticalScrollFactor();
                    int scrollAmount = (int) (delta * scrollFactor);
                    if (scrollAmount != 0) {
                        smoothScrollBy(0, scrollAmount);
                        return true;
                    }
                    return true;
                }
                return super.onGenericMotionEvent(event);
            }
        };
        scrollView.setFillViewport(true);
        scrollView.setSmoothScrollingEnabled(true);
        // CRITICAL: ScrollView must be focusable to receive rotary input
        scrollView.setFocusable(true);
        scrollView.setFocusableInTouchMode(true);
        scrollView.addView(layout);
        setContentView(scrollView);

        // Request focus so rotary crown events come to the ScrollView
        scrollView.requestFocus();

        titleText.setText("Webull");
        balanceText.setText("Loading...");

        loadPositions();
    }

    private void loadPositions() {
        titleText.setText("Loading...");
        refreshButton.setText("...");
        refreshButton.setEnabled(false);

        executor.execute(() -> {
            try {
                URL url = new URL(POSITIONS_URL);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);

                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
                reader.close();
                conn.disconnect();

                JSONObject data = new JSONObject(sb.toString());
                handler.post(() -> displayPositions(data));
            } catch (Exception e) {
                handler.post(() -> {
                    titleText.setText("Webull");
                    balanceText.setText("Error: " + e.getMessage());
                    refreshButton.setText("REFRESH");
                    refreshButton.setEnabled(true);
                });
            }
        });
    }

    private void displayPositions(JSONObject data) {
        try {
            JSONObject balance = data.getJSONObject("balance");
            double nlv = balance.optDouble("net_liquidation", 0);
            double bp = balance.optDouble("day_buying_power", 0);
            double totalUpnl = balance.optDouble("total_upnl", 0);
            String timestamp = data.optString("timestamp", "");

            titleText.setText("Webull Positions");
            balanceText.setText(
                "Net Liq: $" + String.format("%.2f", nlv) + "\n" +
                "Day BP: $" + String.format("%.2f", bp) + "\n" +
                "Total P/L: " + (totalUpnl >= 0 ? "+" : "") + String.format("%.2f", totalUpnl) +
                "  " + timestamp + " ET"
            );
            balanceText.setTextColor(totalUpnl >= 0 ? 0xFF4CAF50 : 0xFFF44336);

            positionsContainer.removeAllViews();
            currentPositions.clear();

            JSONArray positions = data.getJSONArray("positions");
            if (positions.length() == 0) {
                TextView empty = new TextView(this);
                empty.setText("No open positions");
                empty.setTextSize(12);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(20, 20, 20, 20);
                empty.setTextColor(0xFF888888);
                positionsContainer.addView(empty);
            } else {
                for (int i = 0; i < positions.length(); i++) {
                    JSONObject pos = positions.getJSONObject(i);
                    currentPositions.add(pos);
                    positionsContainer.addView(createPositionRow(pos, i));
                }
            }

            refreshButton.setText("REFRESH");
            refreshButton.setEnabled(true);

            // Re-request focus for rotary input after content changes
            scrollView.requestFocus();
        } catch (Exception e) {
            titleText.setText("Webull");
            balanceText.setText("Parse error: " + e.getMessage());
            refreshButton.setText("REFRESH");
            refreshButton.setEnabled(true);
        }
    }

    private View createPositionRow(JSONObject pos, int index) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(15, 10, 15, 10);
        row.setMinimumHeight(60);

        try {
            String symbol = pos.getString("symbol");
            String side = pos.getString("side");
            int qty = pos.getInt("qty");
            double upnl = pos.getDouble("upnl");
            boolean positive = pos.getBoolean("upnl_positive");

            // Symbol + side
            TextView symText = new TextView(this);
            symText.setText(symbol + "\n" + side);
            symText.setTextSize(11);
            symText.setTextColor(0xFFFFFFFF);
            symText.setPadding(0, 0, 10, 0);
            LinearLayout.LayoutParams symParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f);
            symText.setLayoutParams(symParams);

            // Qty
            TextView qtyText = new TextView(this);
            qtyText.setText(qty + " sh");
            qtyText.setTextSize(10);
            qtyText.setTextColor(0xFFAAAAAA);
            qtyText.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams qtyParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            qtyText.setLayoutParams(qtyParams);

            // P/L
            TextView pnlText = new TextView(this);
            pnlText.setText((positive ? "+" : "") + String.format("%.2f", upnl));
            pnlText.setTextSize(11);
            pnlText.setTextColor(positive ? 0xFF4CAF50 : 0xFFF44336);
            pnlText.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams pnlParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f);
            pnlText.setLayoutParams(pnlParams);

            row.addView(symText);
            row.addView(qtyText);
            row.addView(pnlText);

            // Highlight background
            row.setBackgroundColor(positive ? 0xFF1B3A1B : 0xFF3A1B1B);

            // Click → detail view
            row.setOnClickListener(v -> showPositionDetail(pos));

        } catch (Exception e) {
            TextView err = new TextView(this);
            err.setText("Error: " + e.getMessage());
            err.setTextSize(10);
            row.addView(err);
        }

        return row;
    }

    private void showPositionDetail(JSONObject pos) {
        showingDetail = true;
        positionsContainer.removeAllViews();

        try {
            String symbol = pos.getString("symbol");
            String side = pos.getString("side");
            int qty = pos.getInt("qty");
            double upnl = pos.getDouble("upnl");
            boolean positive = pos.getBoolean("upnl_positive");
            double avgPrice = pos.getDouble("avg_price");
            double lastPrice = pos.getDouble("last_price");

            // Title
            titleText.setText(symbol + " — " + side);

            // Position info
            TextView info = new TextView(this);
            info.setTextSize(12);
            info.setGravity(Gravity.CENTER);
            info.setPadding(20, 10, 20, 5);
            info.setTextColor(0xFFFFFFFF);
            info.setText(
                qty + " shares\n" +
                "Avg: $" + String.format("%.2f", avgPrice) + "\n" +
                "Last: $" + String.format("%.2f", lastPrice) + "\n" +
                "Open P/L: " + (positive ? "+" : "") + "$" + String.format("%.2f", upnl)
            );
            info.setBackgroundColor(positive ? 0xFF1B3A1B : 0xFF3A1B1B);

            // Close button
            Button closeButton = new Button(this);
            closeButton.setText("CLOSE AT MARKET");
            closeButton.setTextSize(12);
            closeButton.setBackgroundColor(0xFFF44336);
            closeButton.setTextColor(0xFFFFFFFF);
            closeButton.setPadding(20, 12, 20, 12);
            closeButton.setOnClickListener(v -> confirmClose(symbol));

            // Back button
            Button backButton = new Button(this);
            backButton.setText("BACK");
            backButton.setTextSize(11);
            backButton.setPadding(20, 8, 20, 8);
            backButton.setOnClickListener(v -> {
                showingDetail = false;
                loadPositions();
            });

            positionsContainer.addView(info);
            positionsContainer.addView(closeButton);
            positionsContainer.addView(backButton);

            // Hide balance text during detail
            balanceText.setText("");

        } catch (Exception e) {
            balanceText.setText("Detail error: " + e.getMessage());
        }
    }

    private void confirmClose(String ticker) {
        // Show confirmation UI
        positionsContainer.removeAllViews();

        TextView confirmText = new TextView(this);
        confirmText.setText("Close " + ticker + " at market?\n\nThis will cancel any\nstops/targets and sell\nall shares.");
        confirmText.setTextSize(12);
        confirmText.setGravity(Gravity.CENTER);
        confirmText.setPadding(20, 15, 20, 15);
        confirmText.setTextColor(0xFFFFFFFF);

        Button yesButton = new Button(this);
        yesButton.setText("YES, CLOSE");
        yesButton.setTextSize(12);
        yesButton.setBackgroundColor(0xFFF44336);
        yesButton.setTextColor(0xFFFFFFFF);
        yesButton.setOnClickListener(v -> executeClose(ticker));

        Button noButton = new Button(this);
        noButton.setText("CANCEL");
        noButton.setTextSize(11);
        noButton.setOnClickListener(v -> loadPositions());

        positionsContainer.addView(confirmText);
        positionsContainer.addView(yesButton);
        positionsContainer.addView(noButton);
    }

    private void executeClose(String ticker) {
        // Show "closing..." message
        positionsContainer.removeAllViews();
        TextView closing = new TextView(this);
        closing.setText("Closing " + ticker + "...");
        closing.setTextSize(13);
        closing.setGravity(Gravity.CENTER);
        closing.setPadding(20, 30, 20, 20);
        closing.setTextColor(0xFFFF9800);
        positionsContainer.addView(closing);

        executor.execute(() -> {
            try {
                URL url = new URL(CLOSE_URL);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setDoOutput(true);

                String body = "{\"ticker\":\"" + ticker + "\"}";
                OutputStream os = conn.getOutputStream();
                os.write(body.getBytes());
                os.flush();
                os.close();

                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
                reader.close();
                conn.disconnect();

                JSONObject result = new JSONObject(sb.toString());
                boolean success = result.optBoolean("success", false);
                String message = result.optString("message", result.optString("error", "Unknown"));

                handler.post(() -> {
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                    showingDetail = false;
                    loadPositions();
                });
            } catch (Exception e) {
                handler.post(() -> {
                    Toast.makeText(this, "Close failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    loadPositions();
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (executor != null) {
            executor.shutdown();
        }
        super.onDestroy();
    }
}
