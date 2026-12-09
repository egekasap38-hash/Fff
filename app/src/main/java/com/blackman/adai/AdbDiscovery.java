package com.blackman.adai;
import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import java.io.IOException;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.util.Enumeration;
import java.util.concurrent.atomic.AtomicBoolean;

/** Local-only mDNS discovery for Android Wireless Debugging services. */
final class AdbDiscovery {
    interface Callback { void onPortChanged(int port); }
    private final NsdManager manager;
    private final String serviceType;
    private final Callback callback;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile String activeName = "";
    private volatile NsdManager.DiscoveryListener discoveryListener;

    AdbDiscovery(Context context, String serviceType, Callback callback) {
        manager = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        this.serviceType = serviceType;
        this.callback = callback;
    }
    void start() {
        if (manager == null || !running.compareAndSet(false, true)) return;
        NsdManager.DiscoveryListener listener = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String type) {}
            @Override public void onStartDiscoveryFailed(String type, int code) { running.set(false); notifyPort(-1); }
            @Override public void onStopDiscoveryFailed(String type, int code) { try { manager.stopServiceDiscovery(this); } catch (Throwable ignored) {} }
            @Override public void onDiscoveryStopped(String type) { running.set(false); }
            @Override public void onServiceFound(NsdServiceInfo info) {
                if (info == null) return;
                try {
                    manager.resolveService(info, new NsdManager.ResolveListener() {
                        @Override public void onResolveFailed(NsdServiceInfo service, int code) {}
                        @Override public void onServiceResolved(NsdServiceInfo service) {
                            if (!running.get() || service == null || service.getHost() == null) return;
                            int port = service.getPort();
                            if (port > 0 && isThisDevice(service.getHost()) && isPortListening(port)) {
                                activeName = service.getServiceName() == null ? "" : service.getServiceName();
                                notifyPort(port);
                            }
                        }
                    });
                } catch (Throwable ignored) {}
            }
            @Override public void onServiceLost(NsdServiceInfo info) {
                if (info != null && info.getServiceName() != null && info.getServiceName().equals(activeName)) {
                    activeName = ""; notifyPort(-1);
                }
            }
        };
        discoveryListener = listener;
        try { manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener); }
        catch (Throwable error) { running.set(false); notifyPort(-1); }
    }
    void stop() {
        if (!running.getAndSet(false)) return;
        NsdManager.DiscoveryListener listener = discoveryListener;
        if (listener != null) try { manager.stopServiceDiscovery(listener); } catch (Throwable ignored) {}
    }
    private void notifyPort(int port) { if (callback != null) callback.onPortChanged(port); }
    private static boolean isThisDevice(InetAddress address) {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces == null) return false;
            while (interfaces.hasMoreElements()) {
                Enumeration<InetAddress> addresses = interfaces.nextElement().getInetAddresses();
                while (addresses.hasMoreElements())
                    if (java.util.Arrays.equals(addresses.nextElement().getAddress(), address.getAddress())) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }
    private static boolean isPortListening(int port) {
        try (ServerSocket socket = new ServerSocket()) {
            socket.setReuseAddress(false);
            socket.bind(new java.net.InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 1);
            return false;
        } catch (IOException | SecurityException error) { return true; }
    }
}
