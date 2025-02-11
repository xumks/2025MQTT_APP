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
    private String mqttSubTopic = "zngz";
    private String mqttPubTopic = "1234";

    private Handler handler;
    private MqttClient client;
    private MqttConnectOptions options;
    private ScheduledExecutorService scheduler;

    // UI components
    private ImageView csbF, csbZ, csbY;
    private TextView lightIntensityText, ledBrightnessText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Initialize MQTT
        init();
        startReconnect();

        // Initialize UI components
        csbF = findViewById(R.id.csb_f);
        csbZ = findViewById(R.id.csb_z);
        csbY = findViewById(R.id.csb_y);
        lightIntensityText = findViewById(R.id.lightIntensityText);
        ledBrightnessText = findViewById(R.id.ledBrightnessText);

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
            String csbFStatus = jsonObject.optString("csb_f", "0");
            String csbZStatus = jsonObject.optString("csb_z", "0");
            String csbYStatus = jsonObject.optString("csb_y", "0");

            updateCSBImage(csbF, csbFStatus, R.drawable.csb_f, R.drawable.csb_f1);
            updateCSBImage(csbZ, csbZStatus, R.drawable.csb_z, R.drawable.csb_z1);
            updateCSBImage(csbY, csbYStatus, R.drawable.csb_y, R.drawable.csb_y1);

            // Handle light intensity
            String guangxian = jsonObject.optString("guangxian", "0");
            lightIntensityText.setText("环境光强度百分比: " + guangxian + "%");

            // Handle LED brightness
            String sengguang = jsonObject.optString("sengguang", "0");
            ledBrightnessText.setText("照明灯光强度等级: " + sengguang);

            // Handle SOS
            String sosValue = jsonObject.optString("SOS", "0");
            if ("1".equals(sosValue)) {
                handleSOS();
            }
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

    private void handleSOS() {
        // 获取输入框中的电话号码
        EditText phoneNumberInput = findViewById(R.id.phoneNumberInput);
        String phoneNumber = phoneNumberInput.getText().toString().trim();

        // 获取SOS图标的 ImageView
        ImageView sosIcon = findViewById(R.id.sosIcon);

        // 检查电话号码是否有效
        if (phoneNumber.isEmpty()) {
            Toast.makeText(MainActivity.this, "请输入有效的电话号码", Toast.LENGTH_SHORT).show();
            return;
        }

        // 更新SOS图标
        sosIcon.setImageResource(R.drawable.icon_sos1);  // 更新为 SOS 图标

        // 发送短信
        if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
            sendSMS(phoneNumber);

//            // 拨打电话
//            if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
//                makePhoneCall(phoneNumber);
//            } else {
//                ActivityCompat.requestPermissions(MainActivity.this, new String[]{Manifest.permission.CALL_PHONE}, 1);
//            }
        } else {
            ActivityCompat.requestPermissions(MainActivity.this, new String[]{Manifest.permission.SEND_SMS}, 1);
        }
    }

    private void sendSMS(String phoneNumber) {
        SmsManager smsManager = SmsManager.getDefault();
        smsManager.sendTextMessage(phoneNumber, null, "您好，我是AAA，目前遇到了紧急情况，我无法自行处理，急需你的帮助", null, null);
//        smsManager.sendTextMessage(phoneNumber, null, "sos", null, null);
        runOnUiThread(() -> Toast.makeText(MainActivity.this, "短信已发送", Toast.LENGTH_SHORT).show());
    }

    private void makePhoneCall(String phoneNumber) {
        Intent callIntent = new Intent(Intent.ACTION_CALL);
        callIntent.setData(Uri.parse("tel:" + phoneNumber));
        startActivity(callIntent);
        runOnUiThread(() -> Toast.makeText(MainActivity.this, "正在拨打电话...", Toast.LENGTH_SHORT).show());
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