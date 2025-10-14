package com.example.a2025_guaizhang;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Message;
import android.telephony.SmsManager;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallback;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.Charset;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity {

    private String host = "tcp://broker.emqx.io:1883";
    private String userName = "emqx";
    private String passWord = "public";
    private String mqttId = "mqttdemo111";
    private String mqttSubTopic = "znsl";      //接收下位机
    private String mqttPubTopic = "znsl_cmd";      //下发指令给下位机

    private Handler handler;
    private MqttClient client;
    private MqttConnectOptions options;
    private ScheduledExecutorService scheduler;

    // UI components
    private TextView lightIntensityText, postureDistanceText, eyeDistanceText, warningStatusText;
    private Button saveThresholdButton;

    private GestureDetector gestureDetector;
    private boolean isClickable = true; // 标记是否可以点击

    // 定义阈值变量
    private int lightThreshold = 60;      // 默认光线阈值
    private int postureThreshold = 30;    // 默认坐姿距离阈值
    private int eyeThreshold = 25;        // 默认用眼距离阈值

    // 音频播放器
    private MediaPlayer mediaPlayer;

    // 记录上一次的状态
    private boolean lastLightNormal = true;
    private boolean lastPostureNormal = true;
    private boolean lastEyeNormal = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // 初始化音频播放器
        initMediaPlayer();

        // Initialize MQTT
        init();
        startReconnect();

        // Initialize UI components
        lightIntensityText = findViewById(R.id.lightIntensityText);
        postureDistanceText = findViewById(R.id.postureDistanceText);
        eyeDistanceText = findViewById(R.id.eyeDistanceText);
        warningStatusText = findViewById(R.id.warningStatusText);

        // 初始化 GestureDetector
        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                // 查找点击的卡片
                for (int cardId : new int[]{R.id.lightIntensityCard, R.id.postureDistanceCard, R.id.eyeDistanceCard}) {
                    CardView card = findViewById(cardId);
                    if (isEventInsideView(e, card)) {
                        // 获取当前卡片的阈值 TextView
                        TextView thresholdView = null;
                        String cardIdName = getResources().getResourceEntryName(cardId); // 获取资源名称
                        switch (cardIdName) {
                            case "lightIntensityCard":
                                thresholdView = findViewById(R.id.lightIntensityThreshold);
                                break;
                            case "postureDistanceCard":
                                thresholdView = findViewById(R.id.postureDistanceThreshold);
                                break;
                            case "eyeDistanceCard":
                                thresholdView = findViewById(R.id.eyeDistanceThreshold);
                                break;
                        }

                        // 处理双击事件
                        if (thresholdView != null) {
                            String cardName = "";
                            switch (cardIdName) {
                                case "lightIntensityCard":
                                    cardName = "光线强度";
                                    break;
                                case "postureDistanceCard":
                                    cardName = "坐姿距离";
                                    break;
                                case "eyeDistanceCard":
                                    cardName = "用眼距离";
                                    break;
                            }
                            handleDoubleTap(thresholdView, cardName);
                        }
                        return true;
                    }
                }
                return false;
            }
        });

        // 为每个卡片设置触摸事件监听器
        setupCardDoubleTap(R.id.lightIntensityCard);
        setupCardDoubleTap(R.id.postureDistanceCard);
        setupCardDoubleTap(R.id.eyeDistanceCard);

        // Create Handler to handle MQTT messages
        handler = new Handler(msg -> {
            switch (msg.what) {
                case 3: // Received MQTT message
                    String receivedMessage = msg.obj.toString();
                    // Parse received message
                    try {
                        JSONObject jsonObject = new JSONObject(receivedMessage);
                        handleReceivedData(jsonObject);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                    break;
                case 30: // MQTT connection failed
                    Toast.makeText(MainActivity.this, "Connection failed", Toast.LENGTH_SHORT).show();
                    updateConnectionStatus(false);
                    break;
                case 31: // MQTT connection succeeded
                    Toast.makeText(MainActivity.this, "Connection successful", Toast.LENGTH_SHORT).show();
                    updateConnectionStatus(true);
                    try {
                        client.subscribe(mqttSubTopic, 2);
                    } catch (MqttException e) {
                        e.printStackTrace();
                    }
                    break;
            }
            return true;
        });
    }

    private void initMediaPlayer() {
        // 初始化MediaPlayer
        mediaPlayer = new MediaPlayer();
    }

    private void playAlertSound(int soundResource) {
        try {
            if (mediaPlayer.isPlaying()) {
                mediaPlayer.stop();
            }
            mediaPlayer.reset();
            mediaPlayer = MediaPlayer.create(this, soundResource);
            mediaPlayer.setVolume(1.0f, 1.0f);
            mediaPlayer.start();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private boolean isEventInsideView(MotionEvent event, View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        int x = location[0];
        int y = location[1];
        int width = view.getWidth();
        int height = view.getHeight();
        return event.getRawX() >= x && event.getRawX() <= x + width && event.getRawY() >= y && event.getRawY() <= y + height;
    }

    private void init() {
        try {
            client = new MqttClient(host, mqttId, new MemoryPersistence());
            options = new MqttConnectOptions();
            options.setCleanSession(true);
            options.setUserName(userName);
            options.setPassword(passWord.toCharArray());
            options.setConnectionTimeout(10);
            options.setKeepAliveInterval(20);

            client.setCallback(new MqttCallback() {
                @Override
                public void connectionLost(Throwable cause) {
                    System.out.println("MQTT connection lost");
                    updateConnectionStatus(false);
                    // 连接丢失后，尝试重连
                    MqttConnect();
                }

                @Override
                public void deliveryComplete(IMqttDeliveryToken token) {
                    System.out.println("Message delivery complete");
                }

                @Override
                public void messageArrived(String topic, MqttMessage message) throws Exception {
                    String messageStr = new String(message.getPayload(), Charset.forName("UTF-8"));
                    Message msg = new Message();
                    msg.what = 3;
                    msg.obj = messageStr;
                    handler.sendMessage(msg);
                }
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void MqttConnect() {
        new Thread(() -> {
            try {
                if (!client.isConnected()) {
                    client.connect(options);
                    Message msg = new Message();
                    if (client.isConnected()) {
                        msg.what = 31; // Connection successful
                    } else {
                        msg.what = 30; // Connection failed
                    }
                    handler.sendMessage(msg);
                }
            } catch (Exception e) {
                e.printStackTrace();
                Message msg = new Message();
                msg.what = 30; // Connection failed
                handler.sendMessage(msg);
            }
        }).start();
    }

    private void startReconnect() {
        scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleAtFixedRate(() -> {
            if (!client.isConnected()) {
                MqttConnect();
            }
        }, 0, 30, TimeUnit.SECONDS); // 将重连间隔调整为 30 秒
    }

    private void handleReceivedData(JSONObject jsonObject) {
        try {
            // 解析传感器数据
            int light = jsonObject.optInt("light", 0);
            int postureDist = jsonObject.optInt("posture_dist", 0);
            int eyeDist = jsonObject.optInt("eye_dist", 0);
            int warning = jsonObject.optInt("warning", 0);

            // 更新UI
            runOnUiThread(() -> {
                lightIntensityText.setText(light + " lux");
                postureDistanceText.setText(postureDist + " cm");
                eyeDistanceText.setText(eyeDist + " cm");

                String warningStatus = warning == 1 ? "警告" : "正常";
                int warningColor = warning == 1 ? getResources().getColor(android.R.color.holo_red_dark) :
                        getResources().getColor(android.R.color.holo_green_dark);
                warningStatusText.setText(warningStatus);
                warningStatusText.setTextColor(warningColor);

                // 检查是否超过阈值并显示警告图标和更新状态指示器
                checkThreshold(light, postureDist, eyeDist, warning);
                updateStatusIndicators(light, postureDist, eyeDist);

                // 检查状态变化并播放报警音
                checkStatusChangeAndPlaySound(light, postureDist, eyeDist);
            });

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void checkStatusChangeAndPlaySound(int light, int postureDist, int eyeDist) {
        // 检查当前状态
        boolean currentLightNormal = light >= lightThreshold;
        boolean currentPostureNormal = postureDist >= postureThreshold;
        boolean currentEyeNormal = eyeDist >= eyeThreshold;

        // 检查光线状态变化（正常→异常）
        if (lastLightNormal && !currentLightNormal) {
            playAlertSound(R.raw.alert_1); // 播放1.mp3
            Toast.makeText(this, "光线强度异常！", Toast.LENGTH_SHORT).show();
        }

        // 检查坐姿状态变化（正常→异常）
        if (lastPostureNormal && !currentPostureNormal) {
            playAlertSound(R.raw.alert_2); // 播放2.mp3
            Toast.makeText(this, "坐姿距离异常！", Toast.LENGTH_SHORT).show();
        }

        // 检查用眼距离状态变化（正常→异常）
        if (lastEyeNormal && !currentEyeNormal) {
            playAlertSound(R.raw.alert_3); // 播放3.mp3
            Toast.makeText(this, "用眼距离异常！", Toast.LENGTH_SHORT).show();
        }

        // 更新上一次的状态记录
        lastLightNormal = currentLightNormal;
        lastPostureNormal = currentPostureNormal;
        lastEyeNormal = currentEyeNormal;
    }

    private void checkThreshold(int light, int postureDist, int eyeDist, int warning) {
        // 获取警告图标
        ImageView lightAlertIcon = findViewById(R.id.lightIntensityAlertIcon);
        ImageView postureAlertIcon = findViewById(R.id.postureDistanceAlertIcon);
        ImageView eyeAlertIcon = findViewById(R.id.eyeDistanceAlertIcon);
        ImageView warningAlertIcon = findViewById(R.id.warningStatusAlertIcon);

        // 检查并显示警告图标
        lightAlertIcon.setVisibility(light < lightThreshold ? View.VISIBLE : View.GONE);
        postureAlertIcon.setVisibility(postureDist < postureThreshold ? View.VISIBLE : View.GONE);
        eyeAlertIcon.setVisibility(eyeDist < eyeThreshold ? View.VISIBLE : View.GONE);
        warningAlertIcon.setVisibility(warning == 1 ? View.VISIBLE : View.GONE);
    }

    private void setupCardDoubleTap(int cardId) {
        CardView card = findViewById(cardId);
        // 为每个卡片设置触摸事件监听器
        card.setOnTouchListener((v, event) -> {
            // 将触摸事件传递给 GestureDetector
            gestureDetector.onTouchEvent(event);
            return true; // 返回 true 表示事件已被处理
        });
    }

    private void handleDoubleTap(TextView thresholdView, String cardName) {
        // 创建对话框
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
        builder.setTitle("设置 " + cardName + " 阈值");
        builder.setMessage("请输入新的阈值：");

        // 自定义对话框布局
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_threshold_input, null);
        builder.setView(dialogView);

        // 获取输入框
        EditText inputEditText = dialogView.findViewById(R.id.thresholdInput);

        builder.setPositiveButton("确定", (dialog, which) -> {
            if (isClickable) {
                isClickable = false; // 禁止再次点击
                // 一段时间后允许再次点击
                new Handler().postDelayed(() -> isClickable = true, 500);

                // 获取用户输入的值
                String newThreshold = inputEditText.getText().toString().trim();
                if (!newThreshold.isEmpty()) {
                    int thresholdValue = Integer.parseInt(newThreshold);
                    thresholdView.setText("阈值: " + newThreshold + (cardName.equals("光线强度") ? " lux" : " cm"));

                    // 根据卡片名称更新对应的阈值
                    switch (cardName) {
                        case "光线强度":
                            lightThreshold = thresholdValue;
                            break;
                        case "坐姿距离":
                            postureThreshold = thresholdValue;
                            break;
                        case "用眼距离":
                            eyeThreshold = thresholdValue;
                            break;
                    }

                    // 创建JSON对象并发送新的阈值
                    JSONObject thresholdData = new JSONObject();
                    try {
                        thresholdData.put("light_th", lightThreshold);
                        thresholdData.put("posture_th", postureThreshold);
                        thresholdData.put("eye_th", eyeThreshold);

                        // 发送MQTT消息
                        if (client != null && client.isConnected()) {
                            MqttMessage message = new MqttMessage(thresholdData.toString().getBytes(Charset.forName("UTF-8")));
                            client.publish(mqttPubTopic, message);
                            Toast.makeText(MainActivity.this, "阈值已更新并发送", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(MainActivity.this, "MQTT未连接，无法发送阈值", Toast.LENGTH_SHORT).show();
                        }
                    } catch (JSONException | MqttException e) {
                        e.printStackTrace();
                        Toast.makeText(MainActivity.this, "发送阈值失败", Toast.LENGTH_SHORT).show();
                    }

                    dialog.dismiss(); // 关闭对话框
                } else {
                    Toast.makeText(MainActivity.this, "输入的阈值不能为空", Toast.LENGTH_SHORT).show();
                }
            }
        });

        builder.setNegativeButton("取消", (dialog, which) -> {
            dialog.dismiss(); // 关闭对话框
        });
        android.app.AlertDialog dialog = builder.create();
        dialog.show();
    }

    // 更新连接状态显示
    private void updateConnectionStatus(boolean isConnected) {
        runOnUiThread(() -> {
            View connectionStatus = findViewById(R.id.connectionStatus);
            TextView connectionStatusText = findViewById(R.id.connectionStatusText);

            if (isConnected) {
                connectionStatus.setBackgroundResource(R.drawable.circle_online);
                connectionStatusText.setText("在线");
            } else {
                connectionStatus.setBackgroundResource(R.drawable.circle_offline);
                connectionStatusText.setText("离线");
            }
        });
    }

    // 更新状态指示器
    private void updateStatusIndicators(int light, int postureDist, int eyeDist) {
        runOnUiThread(() -> {
            // 更新光线强度状态
            View lightStatus = findViewById(R.id.lightIntensityStatus);
            lightStatus.setBackgroundResource(light < lightThreshold ?
                    R.drawable.circle_warning : R.drawable.circle_normal);

            // 更新坐姿距离状态
            View postureStatus = findViewById(R.id.postureDistanceStatus);
            postureStatus.setBackgroundResource(postureDist < postureThreshold ?
                    R.drawable.circle_warning : R.drawable.circle_normal);

            // 更新用眼距离状态
            View eyeStatus = findViewById(R.id.eyeDistanceStatus);
            eyeStatus.setBackgroundResource(eyeDist < eyeThreshold ?
                    R.drawable.circle_warning : R.drawable.circle_normal);

            // 更新警告状态指示器
            View warningStatus = findViewById(R.id.warningStatusIndicator);
            boolean hasWarning = (light < lightThreshold) || (postureDist < postureThreshold) || (eyeDist < eyeThreshold);
            warningStatus.setBackgroundResource(hasWarning ?
                    R.drawable.circle_warning : R.drawable.circle_normal);
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // 释放MediaPlayer资源
        if (mediaPlayer != null) {
            if (mediaPlayer.isPlaying()) {
                mediaPlayer.stop();
            }
            mediaPlayer.release();
            mediaPlayer = null;
        }

        // 关闭MQTT连接和调度器
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdown();
        }
        if (client != null && client.isConnected()) {
            try {
                client.disconnect();
            } catch (MqttException e) {
                e.printStackTrace();
            }
        }
    }
}