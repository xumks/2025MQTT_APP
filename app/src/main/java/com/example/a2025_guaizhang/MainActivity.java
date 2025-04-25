package com.example.a2025_guaizhang;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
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
    private String mqttSubTopic = "hh_jshj";      //接收下位机
    private String mqttPubTopic = "hh_jshj";      //下发指令给下位机

    private Handler handler;
    private MqttClient client;
    private MqttConnectOptions options;
    private ScheduledExecutorService scheduler;

    // UI components
    private TextView temperatureText, humidityText, lightIntensityText, smokeConcentrationText, flameStatusText;
    private Button saveThresholdButton;

    private GestureDetector gestureDetector;
    private boolean isClickable = true; // 标记是否可以点击

    // 定义阈值变量
    private double tempThreshold = 25.0; // 默认温度阈值
    private double humidityThreshold = 90;    // 默认湿度阈值
    private double coThreshold = 50.0;          // 默认一氧化碳阈值
    private double co2Threshold = 1000.0;       // 默认二氧化碳阈值
    private double flameThreshold = 0.5;      // 默认酒精阈值
    private double lightThreshold = 40;      // 默认氧气阈值
    private double smokeThreshold = 100.0;  // 默认甲酸阈值

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);


        // Initialize MQTT
        init();
        startReconnect();
        

        temperatureText = findViewById(R.id.temperatureText);
        humidityText = findViewById(R.id.humidityText);
        lightIntensityText = findViewById(R.id.lightIntensityText);
        smokeConcentrationText = findViewById(R.id.smokeConcentrationText);
        flameStatusText = findViewById(R.id.flameStatusText);
//        oxygenText = findViewById(R.id.oxygenText);
//        formicAcidText = findViewById(R.id.formicAcidText);

//        saveThresholdButton = findViewById(R.id.saveThresholdButton);
//
//        // 设置点击事件
//        saveThresholdButton.setOnClickListener(v -> {
//            saveThresholdButton_callbk();
//        });

        // 初始化 GestureDetector
        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                // 查找点击的卡片
                for (int cardId : new int[]{R.id.temperatureCard, R.id.humidityCard, R.id.lightIntensityCard, R.id.flameStatusCard, R.id.smokeConcentrationCard}) {
                    CardView card = findViewById(cardId);
                    if (isEventInsideView(e, card)) {
                        // 获取当前卡片的阈值 TextView
                        TextView thresholdView = null;
                        String cardIdName = getResources().getResourceEntryName(cardId); // 获取资源名称
                        switch (cardIdName) {
                            case "temperatureCard":
//                                thresholdView = findViewById(R.id.temperatureThreshold);
                                break;
                            case "humidityCard":
//                                thresholdView = findViewById(R.id.humidityThreshold);
                                break;
                            case "lightIntensityCard":
                                thresholdView = findViewById(R.id.lightIntensityThreshold);
                                break;
//                            case "flameStatusCard":
//                                thresholdView = findViewById(R.id.flameStatusCard);
//                                break;
                            case "smokeConcentrationCard":
                                thresholdView = findViewById(R.id.smokeConcentrationThreshold);
                                break;
                        }

                        // 处理双击事件
                        if (thresholdView != null) {
                            String cardName = "";
                            switch (cardIdName) {
                                case "temperatureCard":
                                    cardName = "温度";
                                    break;
                                case "humidityCard":
                                    cardName = "湿度";
                                    break;
                                case "lightIntensityCard":
                                    cardName = "光线强度";
                                    break;
                                case "flameStatusCard":
                                    cardName = "火焰状态";
                                    break;
                                case "smokeConcentrationCard":
                                    cardName = "烟雾浓度";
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
        setupCardDoubleTap(R.id.temperatureCard);
        setupCardDoubleTap(R.id.humidityCard);
        setupCardDoubleTap(R.id.lightIntensityCard);
        setupCardDoubleTap(R.id.flameStatusCard);
        setupCardDoubleTap(R.id.smokeConcentrationCard);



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
                    break;
                case 31: // MQTT connection succeeded
                    Toast.makeText(MainActivity.this, "Connection successful", Toast.LENGTH_SHORT).show();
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
            // Handle ultrasound images
            String temperature_valstr = jsonObject.optString("temp", "0");
            String humidity_valstr = jsonObject.optString("humi", "0");
            String fire_valstr = jsonObject.optString("fire", "0");
            String light_valstr = jsonObject.optString("light", "0");
            String smoke_valstr = jsonObject.optString("smoke", "0");


            // 解析传感器数据
            double temperature = Double.parseDouble(jsonObject.optString("temp", "0"));
            double humidity = Double.parseDouble(jsonObject.optString("humi", "0"));
            double fire = Double.parseDouble(jsonObject.optString("fire", "0"));
            double light = Double.parseDouble(jsonObject.optString("light", "0"));
            double smoke = Double.parseDouble(jsonObject.optString("smoke", "0"));


            // 更新温度、湿度、PM2.5、甲醛、烟雾浓度
            temperatureText.setText("温度: " + temperature_valstr + "°C");
            humidityText.setText("湿度: " + humidity_valstr + "%");
            lightIntensityText.setText("光线强度: " + light_valstr + "lux");
            smokeConcentrationText.setText("烟雾浓度: " + smoke_valstr + "ppm");
            flameStatusText.setText("火焰状态: " + fire_valstr);

            // 检查是否超过阈值并显示警告图标
            checkThreshold(temperature, humidity, fire, light, smoke);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }


    private void checkThreshold(double temperature, double humidity, double fire, double light, double smoke) {
        // 获取警告图标
        ImageView temperatureAlertIcon = findViewById(R.id.temperatureAlertIcon);
        ImageView humidityAlertIcon = findViewById(R.id.humidityAlertIcon);
        ImageView lightIcon = findViewById(R.id.lightIntensityAlertIcon);
        ImageView fireIcon = findViewById(R.id.flameStatusAlertIcon);
        ImageView smokeIcon = findViewById(R.id.smokeConcentrationAlertIcon);


        // 检查并显示警告图标
        temperatureAlertIcon.setVisibility(temperature <= tempThreshold ? View.VISIBLE : View.GONE);
        humidityAlertIcon.setVisibility(humidity > humidityThreshold ? View.VISIBLE : View.GONE);
        lightIcon.setVisibility(light <= lightThreshold ? View.VISIBLE : View.GONE); // 氧气低于阈值时警告
        fireIcon.setVisibility(fire == 1 ? View.VISIBLE : View.GONE);
        smokeIcon.setVisibility(smoke > smokeThreshold ? View.VISIBLE : View.GONE);
    }

    private void updateCSBImage(ImageView imageView, String status, int defaultImage, int activeImage) {
        if ("1".equals(status)) {
            imageView.setImageResource(activeImage);
        } else {
            imageView.setImageResource(defaultImage);
        }
    }

    private void saveThresholdButton_callbk() {
        // 同步数据
        syncThresholdData();
        // 显示提示信息
        Toast.makeText(MainActivity.this, "各项传感器阈值设置成功", Toast.LENGTH_SHORT).show();
    }

    private void syncThresholdData() {
        // 获取输入的阈值数据
//        String temperatureThresholdStr = ((EditText) findViewById(R.id.temperatureThreshold)).getText().toString();
//        String humidityThresholdStr = ((EditText) findViewById(R.id.humidityThreshold)).getText().toString();
        String lightThresholdStr = ((EditText) findViewById(R.id.lightIntensityThreshold)).getText().toString();
        String smokeThresholdStr = ((EditText) findViewById(R.id.smokeConcentrationThreshold)).getText().toString();


        // 创建一个 JSON 对象来封装数据
        JSONObject thresholdData = new JSONObject();

        try {
            // 将各个阈值放入 JSON 对象中
//            thresholdData.put("temp_yuzi", temperatureThresholdStr);
//            thresholdData.put("humi_yuzi", humidityThresholdStr);
            thresholdData.put("light_yuzi", lightThresholdStr);
            thresholdData.put("smoke_yuzi", smokeThresholdStr);

        } catch (JSONException e) {
            e.printStackTrace();
        }

        // 打印输出 JSON 数据用于调试
        System.out.println("Sending threshold data: " + thresholdData.toString());

        // 通过 MQTT 或其他方式发送数据
        sendTimeDataToWristband(thresholdData);
    }

    // 发送时间数据到手环
    private void sendTimeDataToWristband(JSONObject timeData) {
        if (client != null && client.isConnected()) {
            try {
                // 发送时间数据到手环的订阅主题
                MqttMessage message = new MqttMessage(timeData.toString().getBytes(Charset.forName("UTF-8")));
                client.publish(mqttPubTopic, message);
//                Toast.makeText(MainActivity.this, "湿度同步成功", Toast.LENGTH_SHORT).show();
            } catch (MqttException e) {
                e.printStackTrace();
                Toast.makeText(MainActivity.this, "发送同步失败", Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(MainActivity.this, "MQTT连接失败，无法同步", Toast.LENGTH_SHORT).show();
        }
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


    /**
     * 处理双击事件
     *
     * @param thresholdView 阈值 TextView
     * @param cardName      卡片名称
     */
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
                    double thresholdValue = Double.parseDouble(newThreshold);
                    thresholdView.setText("阈值: " + newThreshold);

                    // 根据卡片名称更新对应的阈值
                    switch (cardName) {
                        case "温度":
                            tempThreshold = thresholdValue;
                            break;
                        case "湿度":
                            humidityThreshold = thresholdValue;
                            break;
                        case "火焰状态":
                            flameThreshold = thresholdValue;
                            break;
                        case "光线强度":
                            lightThreshold = thresholdValue;
                            break;
                        case "烟雾浓度":
                            smokeThreshold = thresholdValue;
                            break;
                    }

                    // 创建JSON对象并发送新的阈值
                    JSONObject thresholdData = new JSONObject();
                    try {
                        thresholdData.put("temp_yuzi", tempThreshold);
                        thresholdData.put("humi_yuzi", humidityThreshold);
                        thresholdData.put("light_yuzi", lightThreshold);
                        thresholdData.put("smoke_yuzi", smokeThreshold);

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
}