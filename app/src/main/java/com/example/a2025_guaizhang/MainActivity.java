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
import android.view.View;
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
    private String mqttSubTopic = "cfhj_bta";      //接收下位机
    private String mqttPubTopic = "cfhj_atb";      //下发指令给下位机

    private Handler handler;
    private MqttClient client;
    private MqttConnectOptions options;
    private ScheduledExecutorService scheduler;

    // UI components
    private TextView temperatureText, humidityText, pm25Text, formaldehydeText, smokeText, alarmStatusText;
    private Button saveThresholdButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Initialize MQTT
        init();
        startReconnect();

        ImageView temperatureAlertIcon = findViewById(R.id.temperatureAlertIcon);
        temperatureAlertIcon.setVisibility(View.VISIBLE);

        temperatureText = findViewById(R.id.temperatureText);
        humidityText = findViewById(R.id.humidityText);
//        pm25Text = findViewById(R.id.pm25Text);
//        formaldehydeText = findViewById(R.id.formaldehydeText);
//        smokeText = findViewById(R.id.smokeText);
//        alarmStatusText = findViewById(R.id.alarmStatusText);
//
//        saveThresholdButton = findViewById(R.id.saveThresholdButton);

//        // 设置点击事件
//        saveThresholdButton.setOnClickListener(v -> {
//            saveThresholdButton_callbk();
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
            String temp_valstr = jsonObject.optString("temp_val", "0");
            String humi_valstr = jsonObject.optString("humi_val", "0");
            String pm25_valstr = jsonObject.optString("pm25_val", "0");
            String jiaqun_valstr = jsonObject.optString("jiaqun_val", "0");
            String yanwu_valstr = jsonObject.optString("yanwu_val", "0");
            String alarm_valstr = jsonObject.optString("alarm_val", "0");

            if ("0".equals(alarm_valstr)) {
                alarmStatusText.setText("报警器: 未触发");
                alarmStatusText.setTextColor(getResources().getColor(R.color.green_color)); // 使用自定义的绿色
            } else {
                alarmStatusText.setText("报警器: 已触发");
                alarmStatusText.setTextColor(getResources().getColor(R.color.red_color)); // 使用自定义的红色
            }

            // 更新温度、湿度、PM2.5、甲醛、烟雾浓度
            temperatureText.setText("温度: " + temp_valstr + "°C");
            humidityText.setText("湿度: " + humi_valstr + "%");
            pm25Text.setText("PM2.5: " + pm25_valstr + "μg/m³");
            formaldehydeText.setText("甲醛: " + jiaqun_valstr + "mg/m³");
            smokeText.setText("烟雾: " + yanwu_valstr + "%");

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

    private void saveThresholdButton_callbk() {
        // 同步数据
        syncThresholdData();
        // 显示提示信息
        Toast.makeText(MainActivity.this, "各项传感器阈值设置成功", Toast.LENGTH_SHORT).show();
    }

    private void syncThresholdData() {
        // 获取输入的阈值数据
//        String temperatureThresholdStr = ((EditText) findViewById(R.id.temperatureThresholdInput)).getText().toString();
//        String humidityThresholdStr = ((EditText) findViewById(R.id.humidityThresholdInput)).getText().toString();
//        String pm25ThresholdStr = ((EditText) findViewById(R.id.pm25ThresholdInput)).getText().toString();
//        String formaldehydeThresholdStr = ((EditText) findViewById(R.id.formaldehydeThresholdInput)).getText().toString();
//        String smokeThresholdStr = ((EditText) findViewById(R.id.smokeThresholdInput)).getText().toString();

        // 创建一个 JSON 对象来封装数据
        JSONObject thresholdData = new JSONObject();

//        try {
//            // 将各个阈值放入 JSON 对象中
//            thresholdData.put("temperature_threshold", temperatureThresholdStr);
//            thresholdData.put("humidity_threshold", humidityThresholdStr);
//            thresholdData.put("pm25_threshold", pm25ThresholdStr);
//            thresholdData.put("formaldehyde_threshold", formaldehydeThresholdStr);
//            thresholdData.put("smoke_threshold", smokeThresholdStr);
//        } catch (JSONException e) {
//            e.printStackTrace();
//        }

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
}

// 设置温度阈值
//TextView temperatureThreshold = findViewById(R.id.temperatureThreshold);
//temperatureThreshold.setText("阈值: 30°C");
//
//// 显示温度报警图标
//ImageView temperatureAlertIcon = findViewById(R.id.temperatureAlertIcon);
//temperatureAlertIcon.setVisibility(View.VISIBLE);