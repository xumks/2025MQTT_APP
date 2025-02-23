package com.example.a2025_guaizhang;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Message;
import android.telephony.SmsManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Button;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallback;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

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
    private String mqttSubTopic = "znjsq";
    private String mqttPubTopic = "znjsq";

    private Handler handler;
    private MqttClient client;
    private MqttConnectOptions options;
    private ScheduledExecutorService scheduler;

    // UI components
    private ImageView humidifierStatusIcon;
    private TextView currentHumidityText, humidifierStatusText, targetHumidityText, waterLevelText;

    private Button decreaseHumidityButton, increaseHumidityButton, openHumidifierButton, closeHumidifierButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Initialize MQTT
        init();
        startReconnect();

        // Initialize UI components
//        humidifierStatusIcon = findViewById(R.id.humidifierStatusIcon);
//
//        currentHumidityText = findViewById(R.id.currentHumidityText);
//        humidifierStatusText = findViewById(R.id.humidifierStatusText);
//        targetHumidityText = findViewById(R.id.targetHumidityText);
//        waterLevelText = findViewById(R.id.waterLevelText);
//
//        decreaseHumidityButton = findViewById(R.id.decreaseHumidityButton);
//        increaseHumidityButton = findViewById(R.id.increaseHumidityButton);
//        openHumidifierButton = findViewById(R.id.openHumidifierButton);
//        closeHumidifierButton = findViewById(R.id.closeHumidifierButton);

        // 设置点击事件
//        decreaseHumidityButton.setOnClickListener(v -> {
//            decreaseHumidityButton_callbk();
//        });
//
//        increaseHumidityButton.setOnClickListener(v -> {
//            increaseHumidityButton_callbk();
//        });
//
//        openHumidifierButton.setOnClickListener(v -> {
//            openHumidifierButton_callbk();
//        });
//
//
//        closeHumidifierButton.setOnClickListener(v -> {
//            closeHumidifierButton_callbk();
//        });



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
                    msg.what = 31; // Connection successful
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
        }, 0, 10, TimeUnit.SECONDS);
    }

    private void handleReceivedData(JSONObject jsonObject) {
        try {
            // Handle ultrasound images
            String humi_valStatus = jsonObject.optString("humi_val", "0");
            String jsqStatus = jsonObject.optString("jsq_status", "0");
            String waterStatus = jsonObject.optString("waster_status", "0");

            if ("1".equals(waterStatus)) {
                waterLevelText.setText("水位状态: 水位正常");
            } else {
                waterLevelText.setText("水位状态: 水位过低");
            }


            currentHumidityText.setText("当前湿度: " + humi_valStatus + "%");
            if ("1".equals(jsqStatus)) {
                humidifierStatusText.setText("加湿器状态: 运行中");
            } else {
                humidifierStatusText.setText("加湿器状态: 睡眠模式");
            }
//            updateCSBImage(humidifierStatusIcon, jsqStatus, R.drawable.icon_jsq_close, R.drawable.icon_jsq_open);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void updateCSBImage(ImageView imageView, String status, int defaultImage, int activeImage) {
        if ("1".equals(status)) {
            imageView.setImageResource(activeImage);
        } else {
            imageView.setImageResource(defaultImage);
        }
    }

    private void decreaseHumidityButton_callbk() {
        // 获取当前目标湿度值
        int currentTargetHumidity = getCurrentTargetHumidity();
        // 减少湿度值
        int newTargetHumidity = Math.max(0, currentTargetHumidity - 1);
        // 更新显示文本
        updateTargetHumidityText(newTargetHumidity);
        // 同步数据
        synchumiData();
        // 显示提示信息
        Toast.makeText(MainActivity.this, "室内湿度设置值减少1", Toast.LENGTH_SHORT).show();
    }

    private void increaseHumidityButton_callbk() {
        // 获取当前目标湿度值
        int currentTargetHumidity = getCurrentTargetHumidity();
        // 增加湿度值
        int newTargetHumidity = Math.min(100, currentTargetHumidity + 1);
        // 更新显示文本
        updateTargetHumidityText(newTargetHumidity);
        // 同步数据
        synchumiData();
        // 显示提示信息
        Toast.makeText(MainActivity.this, "室内湿度设置值增加1", Toast.LENGTH_SHORT).show();
    }

    private int getCurrentTargetHumidity() {
        String targetHumidityTextStr = targetHumidityText.getText().toString();
        // 假设文本格式为 "目标湿度: XX%"，提取 XX 部分
        String humidityValueStr = targetHumidityTextStr.replace("目标湿度: ", "").replace("%", "");
        return Integer.parseInt(humidityValueStr);
    }

    private void updateTargetHumidityText(int humidityValue) {
        targetHumidityText.setText("目标湿度: " + humidityValue + "%");
    }



    private void synchumiData() {
        // 从 targetHumidityText 中提取湿度值
        String targetHumidityTextStr = targetHumidityText.getText().toString();
        // 假设文本格式为 "目标湿度: XX%"，提取 XX 部分
        String set_humi_valStr = targetHumidityTextStr.replace("目标湿度: ", "").replace("%", "");
        int set_humi_val = Integer.parseInt(set_humi_valStr);

        // 创建 JSON 对象
        JSONObject humiData = new JSONObject();
        try {
            humiData.put("set_humi", set_humi_val);
        } catch (Exception e) {
            e.printStackTrace();
        }

        // 打印输出 JSON 数据用于调试
        System.out.println("Sending time data: " + humiData.toString());

        // 通过 MQTT 发送数据
        sendTimeDataToWristband(humiData);
    }

    private void openHumidifierButton_callbk() {
        // 创建 JSON 对象
        JSONObject humiData = new JSONObject();
        try {
            humiData.put("set_jsq", 1);
        } catch (Exception e) {
            e.printStackTrace();
        }
        // 显示提示信息
        Toast.makeText(MainActivity.this, "手动打开加湿器", Toast.LENGTH_SHORT).show();
        // 通过 MQTT 发送数据
        sendTimeDataToWristband(humiData);
    }


    private void closeHumidifierButton_callbk() {
        // 创建 JSON 对象
        JSONObject humiData = new JSONObject();
        try {
            humiData.put("set_jsq", 0);
        } catch (Exception e) {
            e.printStackTrace();
        }
        // 显示提示信息
        Toast.makeText(MainActivity.this, "手动关闭加湿器", Toast.LENGTH_SHORT).show();
        // 通过 MQTT 发送数据
        sendTimeDataToWristband(humiData);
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

}


//{
//        "csb_f": "1",
//        "csb_z": "0",
//        "csb_y": "0",
//        "guangxian": "70",
//        "sengguang": "30",
//        "SOS": "1"
//}