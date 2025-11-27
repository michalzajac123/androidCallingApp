package com.example.supportcallapp;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import org.linphone.core.*;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "LinphoneDebug";
    private Core linphoneCore;
    private CoreListenerStub listener;
    private Button callButton;
    private static final int PERMISSIONS_REQUEST_CODE = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        callButton = findViewById(R.id.buttonCallSupport);
        callButton.setEnabled(false);

        Log.d(TAG, "=== Aplikacja uruchomiona ===");

        if (checkPermissions()) {
            initializeLinphone();
        } else {
            requestPermissions();
        }
    }

    private boolean checkPermissions() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.INTERNET)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private void requestPermissions() {
        Log.d(TAG, "Proszę o uprawnienia...");
        ActivityCompat.requestPermissions(this,
                new String[]{
                        Manifest.permission.RECORD_AUDIO,
                        Manifest.permission.INTERNET,
                        Manifest.permission.ACCESS_NETWORK_STATE
                },
                PERMISSIONS_REQUEST_CODE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSIONS_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "Uprawnienia przyznane");
                initializeLinphone();
            } else {
                Log.e(TAG, "Uprawnienia odrzucone!");
                Toast.makeText(this, "Uprawnienia są wymagane!", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void initializeLinphone() {
        try {
            Log.d(TAG, "=== Inicjalizacja Linphone ===");
            Factory factory = Factory.instance();
            factory.setDebugMode(true, "Linphone");

            linphoneCore = factory.createCore(null, null, this);
            Log.d(TAG, "Core utworzony");

            // Konfiguracja audio
            linphoneCore.setUseFiles(false);
            Log.d(TAG, "Audio: useFiles = false");

            // POPRAWIONA KONFIGURACJA KODEKÓW - tylko najbardziej kompatybilne
            Log.d(TAG, "=== Konfiguracja kodeków audio ===");
            for (PayloadType pt : linphoneCore.getAudioPayloadTypes()) {
                String mime = pt.getMimeType();

                // Włącz TYLKO PCMU i PCMA (najbardziej kompatybilne)
                if (mime.equals("PCMU") || mime.equals("PCMA")) {
                    pt.enable(true);
                    Log.d(TAG, "  -> WŁĄCZONY: " + mime + " - Rate: " + pt.getClockRate());
                } else {
                    pt.enable(false);
                    Log.d(TAG, "  -> WYŁĄCZONY: " + mime);
                }
            }

            // Konfiguracja transportu
            Transports transports = linphoneCore.getTransports();
            transports.setUdpPort(5060);
            transports.setTcpPort(5060);
            linphoneCore.setTransports(transports);
            Log.d(TAG, "Transport: UDP=5060, TCP=5060");

            // Ustaw IPv4 jako preferowany
            linphoneCore.setIpv6Enabled(false);
            Log.d(TAG, "IPv6 wyłączony - używamy tylko IPv4");

            // Zwiększ timeout połączenia
            linphoneCore.setIncTimeout(60);
            Log.d(TAG, "Timeout ustawiony na 60s");

            // KONFIGURACJA NAT/STUN - pomaga z błędem 488
            NatPolicy natPolicy = linphoneCore.createNatPolicy();
            natPolicy.setStunEnabled(true);
            natPolicy.setStunServer("stun.linphone.org");
            linphoneCore.setNatPolicy(natPolicy);
            Log.d(TAG, "STUN włączony: stun.linphone.org");

            // === KONFIGURACJA KONTA ===
            // JEŚLI GUEST MODE NIE DZIAŁA, ODKOMENTUJ TEN KOD I WPISZ DANE:

            String username = "testowyklient123";  // ← Konto aplikacji klienckiej
            String password = "12345678";
            String domain = "sip.linphone.org";

            try {
                Address identity = Factory.instance().createAddress("sip:" + username + "@" + domain);
                Address proxy = Factory.instance().createAddress("sip:" + domain);

                AuthInfo authInfo = Factory.instance().createAuthInfo(
                    username, null, password, null, null, domain, null
                );
                linphoneCore.addAuthInfo(authInfo);
                Log.d(TAG, "AuthInfo dodane");

                AccountParams accountParams = linphoneCore.createAccountParams();
                accountParams.setIdentityAddress(identity);
                accountParams.setServerAddress(proxy);
                accountParams.setRegisterEnabled(true);

                Account account = linphoneCore.createAccount(accountParams);
                linphoneCore.addAccount(account);
                linphoneCore.setDefaultAccount(account);

                Log.d(TAG, "Konto skonfigurowane: " + username + "@" + domain);
            } catch (Exception e) {
                Log.e(TAG, "Błąd konfiguracji konta: " + e.getMessage());
            }

            Log.d(TAG, "Próba dzwonienia w trybie Guest (bez rejestracji)");

            // Listener ze szczegółowymi logami
            listener = new CoreListenerStub() {
                @Override
                public void onCallStateChanged(Core lc, Call call, Call.State state, String message) {
                    Log.d(TAG, "=== Stan połączenia zmieniony ===");
                    Log.d(TAG, "Stan: " + state.toString());
                    Log.d(TAG, "Wiadomość: " + message);

                    if (call != null) {
                        Log.d(TAG, "Remote address: " + call.getRemoteAddress().asString());

                        // Pokaż SDP podczas inicjalizacji połączenia
                        if (state == Call.State.OutgoingProgress) {
                            Log.d(TAG, "=== WYSYŁAM INVITE - sprawdź SDP ===");
                            CallParams params = call.getParams();
                            if (params != null) {
                                Log.d(TAG, "Audio enabled: " + params.isAudioEnabled());
                                Log.d(TAG, "Video enabled: " + params.isVideoEnabled());
                                Log.d(TAG, "Audio direction: " + params.getAudioDirection());
                            }
                        }

                        // Sprawdź używany kodek
                        CallParams params = call.getCurrentParams();
                        if (params != null) {
                            PayloadType audioCodec = params.getUsedAudioPayloadType();
                            if (audioCodec != null) {
                                Log.d(TAG, "Używany kodek: " + audioCodec.getMimeType() +
                                        " @ " + audioCodec.getClockRate() + "Hz");
                            }
                        }

                        // Sprawdź powód błędu
                        if (state == Call.State.Error) {
                            CallLog callLog = call.getCallLog();
                            if (callLog != null) {
                                Log.e(TAG, "=== BŁĄD POŁĄCZENIA ===");
                                Log.e(TAG, "Status: " + callLog.getStatus());
                                ErrorInfo errorInfo = call.getErrorInfo();
                                Log.e(TAG, "Kod błędu: " + errorInfo.getProtocolCode());
                                Log.e(TAG, "Opis błędu: " + errorInfo.getPhrase());
                                Log.e(TAG, "Reason: " + errorInfo.getReason());
                            }
                        }
                    }

                    runOnUiThread(() -> {
                        switch (state) {
                            case OutgoingInit:
                                Toast.makeText(MainActivity.this, "Inicjalizacja...", Toast.LENGTH_SHORT).show();
                                Log.d(TAG, "-> OutgoingInit");
                                break;

                            case OutgoingProgress:
                                Toast.makeText(MainActivity.this, "Wysyłam INVITE...", Toast.LENGTH_SHORT).show();
                                Log.d(TAG, "-> OutgoingProgress");
                                break;

                            case OutgoingRinging:
                                Toast.makeText(MainActivity.this, "Dzwoni...", Toast.LENGTH_SHORT).show();
                                Log.d(TAG, "-> OutgoingRinging");
                                break;

                            case Connected:
                                Toast.makeText(MainActivity.this, "Połączono!", Toast.LENGTH_SHORT).show();
                                Log.d(TAG, "-> Connected");
                                break;

                            case StreamsRunning:
                                Toast.makeText(MainActivity.this, "Rozmowa trwa", Toast.LENGTH_SHORT).show();
                                Log.d(TAG, "-> StreamsRunning - audio powinno działać");
                                break;

                            case End:
                            case Error:
                            case Released:
                                callButton.setVisibility(View.VISIBLE);
                                callButton.setEnabled(true);

                                if (state == Call.State.Error) {
                                    String errorMsg = "Błąd: " + message;
                                    if (call != null) {
                                        ErrorInfo info = call.getErrorInfo();
                                        int code = info.getProtocolCode();
                                        errorMsg = "Błąd " + code + ": " + info.getPhrase();

                                        // Specjalne komunikaty dla typowych błędów
                                        if (code == 488) {
                                            errorMsg += "\n(Problem z kodekami audio)";
                                        } else if (code == 404) {
                                            errorMsg += "\n(Nie znaleziono adresu)";
                                        } else if (code == 486) {
                                            errorMsg += "\n(Zajęty)";
                                        } else if (code == 408) {
                                            errorMsg += "\n(Brak odpowiedzi)";
                                        }
                                    }
                                    Toast.makeText(MainActivity.this, errorMsg, Toast.LENGTH_LONG).show();
                                    Log.e(TAG, "-> Error: " + errorMsg);
                                } else {
                                    Toast.makeText(MainActivity.this, "Rozłączono", Toast.LENGTH_SHORT).show();
                                    Log.d(TAG, "-> " + state.toString());
                                }
                                break;
                        }
                    });
                }

                @Override
                public void onRegistrationStateChanged(Core lc, ProxyConfig cfg, RegistrationState state, String message) {
                    Log.d(TAG, "=== Rejestracja konta SIP ===");
                    Log.d(TAG, "Stan: " + state + " - " + message);

                    runOnUiThread(() -> {
                        if (state == RegistrationState.Ok) {
                            Toast.makeText(MainActivity.this, "Zarejestrowano na serwerze SIP", Toast.LENGTH_SHORT).show();
                        } else if (state == RegistrationState.Failed) {
                            Toast.makeText(MainActivity.this, "Błąd rejestracji: " + message, Toast.LENGTH_LONG).show();
                        }
                    });
                }
            };
            linphoneCore.addListener(listener);

            // Uruchom Core
            linphoneCore.start();
            Log.d(TAG, "Core uruchomiony");

            callButton.setEnabled(true);
            callButton.setOnClickListener(v -> makeCall());

            Toast.makeText(this, "Linphone gotowe", Toast.LENGTH_SHORT).show();
            Log.d(TAG, "=== Inicjalizacja zakończona pomyślnie ===");

        } catch (Exception e) {
            Log.e(TAG, "BŁĄD podczas inicjalizacji: " + e.getMessage());
            e.printStackTrace();
            Toast.makeText(this, "Błąd init: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void makeCall() {
        if (linphoneCore == null) {
            Log.e(TAG, "Core jest null!");
            Toast.makeText(this, "Core nie zainicjalizowany", Toast.LENGTH_SHORT).show();
            return;
        }

        callButton.setVisibility(View.INVISIBLE);
        callButton.setEnabled(false);

        // ADRES SUPPORTU - zmień na właściwy
        String sipAddress = "sip:dupazcipka@sip.linphone.org";

        Log.d(TAG, "=== Próba połączenia ===");
        Log.d(TAG, "Adres docelowy: " + sipAddress);

        try {
            Address remoteAddress = Factory.instance().createAddress(sipAddress);
            Log.d(TAG, "Adres utworzony: " + remoteAddress.asString());

            // POPRAWIONE PARAMETRY POŁĄCZENIA
            CallParams params = linphoneCore.createCallParams(null);

            // Wyraźnie ustaw audio/video
            params.setAudioEnabled(true);
            params.setVideoEnabled(false);
            params.setAudioDirection(MediaDirection.SendRecv);

            // Brak szyfrowania
            params.setMediaEncryption(MediaEncryption.None);

            Log.d(TAG, "Parametry:");
            Log.d(TAG, "  - Audio: " + params.isAudioEnabled() + ", " + params.getAudioDirection());
            Log.d(TAG, "  - Video: " + params.isVideoEnabled());
            Log.d(TAG, "  - Szyfrowanie: " + params.getMediaEncryption());

            // Inicjuj połączenie
            Call call = linphoneCore.inviteAddressWithParams(remoteAddress, params);

            if (call == null) {
                Log.e(TAG, "BŁĄD: inviteAddressWithParams zwróciło null!");
                Toast.makeText(this, "Nie można wykonać połączenia", Toast.LENGTH_LONG).show();
                callButton.setVisibility(View.VISIBLE);
                callButton.setEnabled(true);
            } else {
                Log.d(TAG, "Połączenie zainicjowane pomyślnie");
                Log.d(TAG, "Call ID: " + call.getCallLog().getCallId());
            }

        } catch (Exception e) {
            Log.e(TAG, "WYJĄTEK podczas dzwonienia: " + e.getMessage());
            e.printStackTrace();
            Toast.makeText(this, "Błąd: " + e.getMessage(), Toast.LENGTH_LONG).show();
            callButton.setVisibility(View.VISIBLE);
            callButton.setEnabled(true);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Log.d(TAG, "onResume()");
        if (linphoneCore != null) {
            linphoneCore.enterForeground();
        }
    }

    @Override
    protected void onPause() {
        Log.d(TAG, "onPause()");
        if (linphoneCore != null) {
            linphoneCore.enterBackground();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        Log.d(TAG, "onDestroy()");
        if (linphoneCore != null) {
            linphoneCore.removeListener(listener);
            linphoneCore.stop();
            linphoneCore = null;
        }
        super.onDestroy();
    }
}