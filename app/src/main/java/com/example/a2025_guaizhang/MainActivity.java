package com.example.a2025_guaizhang;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Message;
import android.telephony.SmsManager;
import android.widget.Button;
import android.widget.EditText;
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
    private String mqttSubTopic = "12345";
    private String mqttPubTopic = "1234";

    private Handler handler;
    private MqttClient client;
    private MqttConnectOptions options;
    private ScheduledExecutorService scheduler;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);


        // 初始化 MQTT
        init();
        startReconnect();

        // 创建 Handler 来处理消息
        handler = new Handler(msg -> {
            switch (msg.what) {
                case 3: // 收到 MQTT 消息
                    String receivedMessage = msg.obj.toString();
                    // 解析接收到的消息
                    try {
                        JSONObject jsonObject = new JSONObject(receivedMessage);
                        if (jsonObject.has("SOS")) {
                            String sosValue = jsonObject.getString("SOS");
                            if ("1".equals(sosValue)) {
                                handleSOS();
                            }
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                    break;
                case 30: // MQTT 连接失败
                    Toast.makeText(MainActivity.this, "连接失败", Toast.LENGTH_SHORT).show();
                    break;
                case 31: // MQTT 连接成功
                    Toast.makeText(MainActivity.this, "连接成功", Toast.LENGTH_SHORT).show();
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
                    System.out.println("MQTT 连接丢失");
                }

                @Override
                public void deliveryComplete(IMqttDeliveryToken token) {
                    System.out.println("消息发送成功");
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
                    msg.what = 31; // 连接成功
                    handler.sendMessage(msg);
                }
            } catch (Exception e) {
                e.printStackTrace();
                Message msg = new Message();
                msg.what = 30; // 连接失败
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

    private void publishMessage(String topic, String messageContent) {
        if (client == null || !client.isConnected()) {
            return;
        }
        MqttMessage message = new MqttMessage();
        message.setPayload(messageContent.getBytes());
        try {
            client.publish(topic, message);
        } catch (MqttException e) {
            e.printStackTrace();
        }
    }

    // 处理 SOS 请求，发送短信并拨打电话
    private void handleSOS() {
        // 发送短信
        if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
            SmsManager smsManager = SmsManager.getDefault();
            smsManager.sendTextMessage("15626109196", null, "S0S", null, null);
            runOnUiThread(() -> Toast.makeText(MainActivity.this, "短信已发送", Toast.LENGTH_SHORT).show());

            // 拨打电话
            if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                Intent callIntent = new Intent(Intent.ACTION_CALL);
                callIntent.setData(Uri.parse("tel:15626109196"));
                startActivity(callIntent);
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "正在拨打电话...", Toast.LENGTH_SHORT).show());
            } else {
                ActivityCompat.requestPermissions(MainActivity.this, new String[]{Manifest.permission.CALL_PHONE}, 1);
            }
        } else {
            ActivityCompat.requestPermissions(MainActivity.this, new String[]{Manifest.permission.SEND_SMS}, 1);
        }
    }
}
