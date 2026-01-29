package com.example.a2025_guaizhang;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.app.ActivityCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallback;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity {

    // MQTT配置 - 根据你的ESP01S修改
    private String host = "tcp://broker.emqx.io:1883";
    private String userName = "emqx28APP";
    private String passWord = "public";
    private String mqttId = "mqtt_eye_protect_" + System.currentTimeMillis(); // 使用唯一ID
    private String mqttSubTopic = "znhyy/from_esp";      // 接收下位机
    private String mqttPubTopic = "znhyy/to_esp";  // 下发指令

    // Handler
    private Handler mainHandler;

    // MQTT相关
    private MqttClient client;
    private MqttConnectOptions options;
    private ScheduledExecutorService reconnectExecutor;
    private ExecutorService mqttExecutor;

    // UI组件
    private TextView lightIntensityText, postureDistanceText, eyeTimeText, warningStatusText;
    private TextView lightIntensityThreshold, postureDistanceThreshold, eyeTimeThreshold;
    private TextView todayTotalTime, todayWarningCount, todayAverageTime;

    private RecyclerView historyRecyclerView;
    private HistoryAdapter historyAdapter;

    private GestureDetector gestureDetector;

    // 阈值变量
    private int lightThreshold = 50;
    private int postureThreshold = 5;
    private int eyeTimeThresholdValue = 60;

    // 音频播放器
    private MediaPlayer mediaPlayer;

    // 状态记录
    private boolean lastLightNormal = true;
    private boolean lastPostureNormal = true;
    private boolean lastEyeTimeNormal = true;

    // 历史数据
    private List<HistoryRecord> historyRecords = new ArrayList<>();
    private SharedPreferences sharedPreferences;
    private static final String PREFS_NAME = "EyeProtectionPrefs";
    private static final String HISTORY_KEY = "history_records";

    // 统计数据
    private int todayTotalSeconds = 0;
    private int todayWarningTimes = 0;
    private int todaySessionCount = 0;
    private String currentDate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // 初始化Handler（在主线程）
        mainHandler = new Handler(Looper.getMainLooper());

        // 初始化线程池
        mqttExecutor = Executors.newSingleThreadExecutor();

        // 初始化数据
        initData();

        // 初始化UI
        initUI();

        // 初始化MQTT（在后台线程）
        initMQTTAsync();

        // 检查权限
        checkPermissions();
    }

    private void initData() {
        sharedPreferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        loadHistoryData();
        loadThresholds();
        currentDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
    }

    private void initUI() {
        // 绑定视图
        bindViews();

        // 更新阈值显示
        updateThresholdDisplay();

        // 初始化手势识别
        initGestureDetector();

        // 初始化卡片双击监听
        setupCardDoubleTapListeners();

        // 初始化历史列表
        initHistoryList();

        // 设置底部导航
        setupBottomNavigation();

        // 初始化音频播放器
        initMediaPlayer();
    }

    private void bindViews() {
        lightIntensityText = findViewById(R.id.lightIntensityText);
        postureDistanceText = findViewById(R.id.postureDistanceText);
        eyeTimeText = findViewById(R.id.eyeTimeText);
        warningStatusText = findViewById(R.id.warningStatusText);

        lightIntensityThreshold = findViewById(R.id.lightIntensityThreshold);
        postureDistanceThreshold = findViewById(R.id.postureDistanceThreshold);
        eyeTimeThreshold = findViewById(R.id.eyeTimeThreshold);

        todayTotalTime = findViewById(R.id.todayTotalTime);
        todayWarningCount = findViewById(R.id.todayWarningCount);
        todayAverageTime = findViewById(R.id.todayAverageTime);

        historyRecyclerView = findViewById(R.id.historyRecyclerView);
    }

    private void initGestureDetector() {
        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                handleCardDoubleTap(e);
                return true;
            }
        });
    }

    private void setupCardDoubleTapListeners() {
        int[] cardIds = {R.id.lightIntensityCard, R.id.postureDistanceCard, R.id.eyeTimeCard};
        for (int cardId : cardIds) {
            CardView card = findViewById(cardId);
            card.setOnTouchListener((v, event) -> {
                gestureDetector.onTouchEvent(event);
                return true;
            });
        }
    }

    private void handleCardDoubleTap(MotionEvent e) {
        int[] cardIds = {R.id.lightIntensityCard, R.id.postureDistanceCard, R.id.eyeTimeCard};
        for (int cardId : cardIds) {
            CardView card = findViewById(cardId);
            if (isEventInsideView(e, card)) {
                // 使用if-else代替switch
                String cardName = "";
                int currentThreshold = 0;
                String unit = "";

                if (cardId == R.id.lightIntensityCard) {
                    cardName = "光线强度";
                    currentThreshold = lightThreshold;
                    unit = "lux";
                } else if (cardId == R.id.postureDistanceCard) {
                    cardName = "坐姿距离";
                    currentThreshold = postureThreshold;
                    unit = "cm";
                } else if (cardId == R.id.eyeTimeCard) {
                    cardName = "用眼时长";
                    currentThreshold = eyeTimeThresholdValue;
                    unit = "秒";
                }

                showThresholdDialog(cardId, cardName, currentThreshold, unit);
                break;
            }
        }
    }

    private boolean isEventInsideView(MotionEvent event, View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        int x = location[0];
        int y = location[1];
        int width = view.getWidth();
        int height = view.getHeight();
        return event.getRawX() >= x && event.getRawX() <= x + width &&
                event.getRawY() >= y && event.getRawY() <= y + height;
    }


    private void showThresholdDialog(int cardId, String cardName, int currentThreshold, String unit) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("设置" + cardName + "阈值");

        View dialogView = getLayoutInflater().inflate(R.layout.dialog_threshold_input, null);
        EditText inputEditText = dialogView.findViewById(R.id.thresholdInput);
        inputEditText.setText(String.valueOf(currentThreshold));

        builder.setView(dialogView);

        builder.setPositiveButton("确定", (dialog, which) -> {
            String input = inputEditText.getText().toString().trim();
            if (!input.isEmpty()) {
                try {
                    int newValue = Integer.parseInt(input);
                    updateThreshold(cardId, cardName, newValue, unit);
                } catch (NumberFormatException e) {
                    Toast.makeText(this, "请输入有效数字", Toast.LENGTH_SHORT).show();
                }
            }
        });

        builder.setNegativeButton("取消", null);
        builder.create().show();
    }
    private void updateThreshold(int cardId, String cardName, int newValue, String unit) {
        if (cardId == R.id.lightIntensityCard) {
            lightThreshold = newValue;
            lightIntensityThreshold.setText("阈值: " + newValue + " " + unit);
        } else if (cardId == R.id.postureDistanceCard) {
            postureThreshold = newValue;
            postureDistanceThreshold.setText("阈值: " + newValue + " " + unit);
        } else if (cardId == R.id.eyeTimeCard) {
            eyeTimeThresholdValue = newValue;
            eyeTimeThreshold.setText("阈值: " + newValue + " " + unit);
        }

        saveThresholds();
        sendThresholdsToDevice();
        Toast.makeText(this, cardName + "阈值已更新", Toast.LENGTH_SHORT).show();
    }
    private void initHistoryList() {
        historyRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        historyAdapter = new HistoryAdapter(historyRecords);
        historyRecyclerView.setAdapter(historyAdapter);
        updateTodayStatistics();
    }

    private void setupBottomNavigation() {
        BottomNavigationView bottomNavigationView = findViewById(R.id.bottomNavigationView);
        bottomNavigationView.setOnNavigationItemSelectedListener(item -> {
            if (item.getItemId() == R.id.nav_home) {
                findViewById(R.id.mainContent).setVisibility(View.VISIBLE);
                findViewById(R.id.historyContent).setVisibility(View.GONE);
                return true;
            } else if (item.getItemId() == R.id.nav_history) {
                findViewById(R.id.mainContent).setVisibility(View.GONE);
                findViewById(R.id.historyContent).setVisibility(View.VISIBLE);
                updateTodayStatistics();
                historyAdapter.notifyDataSetChanged();
                return true;
            }
            return false;
        });
    }

    private void initMediaPlayer() {
        mediaPlayer = new MediaPlayer();
    }

    private void playAlertSound(int soundResource) {
        try {
            if (mediaPlayer.isPlaying()) {
                mediaPlayer.stop();
            }
            mediaPlayer.reset();
            mediaPlayer = MediaPlayer.create(this, soundResource);
            mediaPlayer.setVolume(0.5f, 0.5f); // 降低音量避免突然大声
            mediaPlayer.start();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void initMQTTAsync() {
        mqttExecutor.execute(() -> {
            try {
                // 使用唯一的clientId避免冲突
                String uniqueClientId = mqttId + "_" + System.currentTimeMillis();
                client = new MqttClient(host, uniqueClientId, new MemoryPersistence());

                options = new MqttConnectOptions();
                options.setCleanSession(true);
                options.setUserName(userName);
                options.setPassword(passWord.toCharArray());
                options.setConnectionTimeout(10);
                options.setKeepAliveInterval(60);
                options.setAutomaticReconnect(true); // 启用自动重连

                // 设置回调
                client.setCallback(new MqttCallback() {
                    @Override
                    public void connectionLost(Throwable cause) {
                        runOnUiThread(() -> {
                            updateConnectionStatus(false);
                            Toast.makeText(MainActivity.this, "连接断开，正在重连...", Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void deliveryComplete(IMqttDeliveryToken token) {
                        // 消息发送完成
                    }

                    @Override
                    public void messageArrived(String topic, MqttMessage message) {
                        String messageStr = new String(message.getPayload(), StandardCharsets.UTF_8);
                        handleMQTTMessage(messageStr);
                    }
                });

                // 连接MQTT
                connectMQTT();

            } catch (Exception e) {
                e.printStackTrace();
                mainHandler.post(() -> {
                    Toast.makeText(MainActivity.this, "MQTT初始化失败", Toast.LENGTH_SHORT).show();
                    updateConnectionStatus(false);
                });
            }
        });
    }

    private void connectMQTT() {
        mqttExecutor.execute(() -> {
            try {
                if (client != null && !client.isConnected()) {
                    client.connect(options);

                    mainHandler.post(() -> {
                        if (client.isConnected()) {
                            updateConnectionStatus(true);
                            Toast.makeText(MainActivity.this, "MQTT连接成功", Toast.LENGTH_SHORT).show();

                            try {
                                client.subscribe(mqttSubTopic, 1);
                            } catch (MqttException e) {
                                e.printStackTrace();
                            }
                        }
                    });
                }
            } catch (Exception e) {
                e.printStackTrace();
                mainHandler.post(() -> {
                    updateConnectionStatus(false);
                    Toast.makeText(MainActivity.this, "连接失败: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });

                // 3秒后重试
                mainHandler.postDelayed(this::connectMQTT, 3000);
            }
        });
    }

    private void handleMQTTMessage(String message) {
        try {
            JSONObject jsonObject = new JSONObject(message);

            // 解析数据
            int light = jsonObject.optInt("light", 0);
            int csbVal = jsonObject.optInt("csb_val", 0);
            int elapsedSeconds = jsonObject.optInt("elapsed_seconds", 0);

            // 更新数据（在UI线程）
            mainHandler.post(() -> updateUIWithSensorData(light, csbVal, elapsedSeconds));

        } catch (JSONException e) {
            e.printStackTrace();
        }
    }

    private void updateUIWithSensorData(int light, int csbVal, int elapsedSeconds) {
        // 更新文本显示
        lightIntensityText.setText(light + " lux");
        postureDistanceText.setText(csbVal + " cm");
        eyeTimeText.setText(elapsedSeconds + " 秒");

        // 检查警告状态
        boolean lightWarning = light < lightThreshold;
        boolean postureWarning = csbVal < postureThreshold;
        boolean eyeTimeWarning = elapsedSeconds > eyeTimeThresholdValue;
        boolean hasWarning = lightWarning || postureWarning || eyeTimeWarning;

        // 更新警告状态
        String warningStatus = hasWarning ? "警告" : "正常";
        int warningColor = hasWarning ? getResources().getColor(android.R.color.holo_red_dark) :
                getResources().getColor(android.R.color.holo_green_dark);
        warningStatusText.setText(warningStatus);
        warningStatusText.setTextColor(warningColor);

        // 更新警告图标
        updateWarningIcons(lightWarning, postureWarning, eyeTimeWarning);

        // 更新状态指示器
        updateStatusIndicators(lightWarning, postureWarning, eyeTimeWarning);

        // 检查状态变化并播放声音
        checkStatusChange(lightWarning, postureWarning, eyeTimeWarning);

        // 更新统计数据
        updateStatistics(elapsedSeconds, light, csbVal);
    }

    private void updateWarningIcons(boolean lightWarning, boolean postureWarning, boolean eyeTimeWarning) {
        ImageView lightAlertIcon = findViewById(R.id.lightIntensityAlertIcon);
        ImageView postureAlertIcon = findViewById(R.id.postureDistanceAlertIcon);
        ImageView eyeTimeAlertIcon = findViewById(R.id.eyeTimeAlertIcon);
        ImageView warningAlertIcon = findViewById(R.id.warningStatusAlertIcon);

        lightAlertIcon.setVisibility(lightWarning ? View.VISIBLE : View.GONE);
        postureAlertIcon.setVisibility(postureWarning ? View.VISIBLE : View.GONE);
        eyeTimeAlertIcon.setVisibility(eyeTimeWarning ? View.VISIBLE : View.GONE);
        warningAlertIcon.setVisibility(lightWarning || postureWarning || eyeTimeWarning ? View.VISIBLE : View.GONE);
    }

    private void updateStatusIndicators(boolean lightWarning, boolean postureWarning, boolean eyeTimeWarning) {
        View lightStatus = findViewById(R.id.lightIntensityStatus);
        View postureStatus = findViewById(R.id.postureDistanceStatus);
        View eyeStatus = findViewById(R.id.eyeTimeStatus);
        View warningStatus = findViewById(R.id.warningStatusIndicator);

        lightStatus.setBackgroundResource(lightWarning ? R.drawable.circle_warning : R.drawable.circle_normal);
        postureStatus.setBackgroundResource(postureWarning ? R.drawable.circle_warning : R.drawable.circle_normal);
        eyeStatus.setBackgroundResource(eyeTimeWarning ? R.drawable.circle_warning : R.drawable.circle_normal);
        warningStatus.setBackgroundResource(lightWarning || postureWarning || eyeTimeWarning ?
                R.drawable.circle_warning : R.drawable.circle_normal);
    }

    private void checkStatusChange(boolean currentLightWarning, boolean currentPostureWarning, boolean currentEyeTimeWarning) {
        // 检查状态变化
        if (lastLightNormal && currentLightWarning) {
            playAlertSound(R.raw.alert_1);
            Toast.makeText(this, "光线强度异常！", Toast.LENGTH_SHORT).show();
        }

        if (lastPostureNormal && currentPostureWarning) {
            playAlertSound(R.raw.alert_2);
            Toast.makeText(this, "坐姿距离异常！", Toast.LENGTH_SHORT).show();
        }

        if (lastEyeTimeNormal && currentEyeTimeWarning) {
            playAlertSound(R.raw.alert_3);
            Toast.makeText(this, "用眼时长过长！", Toast.LENGTH_SHORT).show();
        }

        // 更新状态记录
        lastLightNormal = !currentLightWarning;
        lastPostureNormal = !currentPostureWarning;
        lastEyeTimeNormal = !currentEyeTimeWarning;
    }

    private void updateStatistics(int elapsedSeconds, int light, int csbVal) {
        todayTotalSeconds = elapsedSeconds;

        // 检查是否有警告
        if (light < lightThreshold || csbVal < postureThreshold || elapsedSeconds > eyeTimeThresholdValue) {
            todayWarningTimes++;
        }

        updateTodayStatistics();
    }

    private void updateTodayStatistics() {
        int totalMinutes = todayTotalSeconds / 60;
        int averageMinutes = todaySessionCount > 0 ? totalMinutes / todaySessionCount : 0;

        todayTotalTime.setText("总时长: " + totalMinutes + " 分钟");
        todayWarningCount.setText("警告次数: " + todayWarningTimes + " 次");
        todayAverageTime.setText("平均用眼: " + averageMinutes + " 分钟/次");
    }

    private void sendThresholdsToDevice() {
        mqttExecutor.execute(() -> {
            try {
                JSONObject thresholdData = new JSONObject();
                thresholdData.put("light_yuzi", lightThreshold);
                thresholdData.put("csb_yuzi", postureThreshold);
                thresholdData.put("eye_yuzi", eyeTimeThresholdValue);

                if (client != null && client.isConnected()) {
                    MqttMessage message = new MqttMessage(thresholdData.toString().getBytes(StandardCharsets.UTF_8));
                    message.setQos(1);
                    client.publish(mqttPubTopic, message);

                    mainHandler.post(() ->
                            Toast.makeText(MainActivity.this, "阈值已发送到设备", Toast.LENGTH_SHORT).show());
                }
            } catch (Exception e) {
                e.printStackTrace();
                mainHandler.post(() ->
                        Toast.makeText(MainActivity.this, "发送失败", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void updateConnectionStatus(boolean isConnected) {
        View connectionStatus = findViewById(R.id.connectionStatus);
        TextView connectionStatusText = findViewById(R.id.connectionStatusText);

        if (isConnected) {
            connectionStatus.setBackgroundResource(R.drawable.circle_online);
            connectionStatusText.setText("在线");
        } else {
            connectionStatus.setBackgroundResource(R.drawable.circle_offline);
            connectionStatusText.setText("离线");
        }
    }

    private void updateThresholdDisplay() {
        lightIntensityThreshold.setText("阈值: " + lightThreshold + " lux");
        postureDistanceThreshold.setText("阈值: " + postureThreshold + " cm");
        eyeTimeThreshold.setText("阈值: " + eyeTimeThresholdValue + " 秒");
    }

    private void checkPermissions() {
        String[] permissions = {
                Manifest.permission.INTERNET,
                Manifest.permission.ACCESS_NETWORK_STATE,
                Manifest.permission.WAKE_LOCK
        };

        List<String> permissionsToRequest = new ArrayList<>();
        for (String permission : permissions) {
            if (ActivityCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(permission);
            }
        }

        if (!permissionsToRequest.isEmpty()) {
            ActivityCompat.requestPermissions(this,
                    permissionsToRequest.toArray(new String[0]), 100);
        }
    }

    // 数据存储方法
    private void loadHistoryData() {
        String historyJson = sharedPreferences.getString(HISTORY_KEY, "");
        if (!historyJson.isEmpty()) {
            Gson gson = new Gson();
            historyRecords = gson.fromJson(historyJson, new TypeToken<List<HistoryRecord>>(){}.getType());
        }
        if (historyRecords == null) {
            historyRecords = new ArrayList<>();
        }
    }

    private void saveHistoryData() {
        Gson gson = new Gson();
        String historyJson = gson.toJson(historyRecords);
        sharedPreferences.edit().putString(HISTORY_KEY, historyJson).apply();
    }

    private void loadThresholds() {
        lightThreshold = sharedPreferences.getInt("light_threshold", 50);
        postureThreshold = sharedPreferences.getInt("posture_threshold", 5);
        eyeTimeThresholdValue = sharedPreferences.getInt("eye_time_threshold", 60);
    }

    private void saveThresholds() {
        sharedPreferences.edit()
                .putInt("light_threshold", lightThreshold)
                .putInt("posture_threshold", postureThreshold)
                .putInt("eye_time_threshold", eyeTimeThresholdValue)
                .apply();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        // 释放资源
        if (mediaPlayer != null) {
            if (mediaPlayer.isPlaying()) {
                mediaPlayer.stop();
            }
            mediaPlayer.release();
        }

        if (mqttExecutor != null && !mqttExecutor.isShutdown()) {
            mqttExecutor.shutdown();
        }

        if (reconnectExecutor != null && !reconnectExecutor.isShutdown()) {
            reconnectExecutor.shutdown();
        }

        if (client != null && client.isConnected()) {
            try {
                client.disconnect();
            } catch (MqttException e) {
                e.printStackTrace();
            }
        }
    }

    // 历史记录数据类
    private static class HistoryRecord {
        String date;
        String startTime;
        int duration;
        int warningCount;
        int lightValue;
    }

    // 历史记录适配器
    private class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.ViewHolder> {
        private List<HistoryRecord> records;

        public HistoryAdapter(List<HistoryRecord> records) {
            this.records = records;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_history_record, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            HistoryRecord record = records.get(position);

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
            holder.dateText.setText(record.date + " " + record.startTime);
            holder.timeText.setText("用时: " + record.duration + " 分钟");
            holder.warningsText.setText("警告: " + record.warningCount + " 次");
            holder.lightText.setText("光线: " + record.lightValue + " lux");

            if (record.warningCount == 0) {
                holder.statusText.setText("正常");
                holder.statusText.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
            } else {
                holder.statusText.setText("异常");
                holder.statusText.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
            }
        }

        @Override
        public int getItemCount() {
            return records.size();
        }

        public class ViewHolder extends RecyclerView.ViewHolder {
            TextView dateText, timeText, warningsText, lightText, statusText;

            public ViewHolder(@NonNull View itemView) {
                super(itemView);
                dateText = itemView.findViewById(R.id.recordDate);
                timeText = itemView.findViewById(R.id.recordTime);
                warningsText = itemView.findViewById(R.id.recordWarnings);
                lightText = itemView.findViewById(R.id.recordLight);
                statusText = itemView.findViewById(R.id.recordStatus);
            }
        }
    }
}