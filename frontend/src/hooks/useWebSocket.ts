import { useEffect, useRef, useState } from 'react';
import { Client, IMessage } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

interface UseWebSocketOptions {
  token: string | null;
  isAdmin: boolean;
  activeRoundId?: number | null;
  onStateChange?: (payload: any) => void;
  onParticipantChange?: (payload: any) => void;
  onRoundChange?: (payload: any) => void;
  onEvent?: (payload: any) => void;
  onNotification?: (payload: any) => void;
}

export function useWebSocket({
  token,
  isAdmin,
  activeRoundId,
  onStateChange,
  onParticipantChange,
  onRoundChange,
  onEvent,
  onNotification,
}: UseWebSocketOptions) {
  const [connected, setConnected] = useState(false);
  const clientRef = useRef<Client | null>(null);
  const callbacksRef = useRef({ onStateChange, onParticipantChange, onRoundChange, onEvent, onNotification });
  callbacksRef.current = { onStateChange, onParticipantChange, onRoundChange, onEvent, onNotification };

  useEffect(() => {
    if (!token) return;
    const wsUrl = import.meta.env.VITE_WS_URL || '/ws';

    const client = new Client({
      webSocketFactory: () => new SockJS(wsUrl),
      connectHeaders: {
        Authorization: `Bearer ${token}`,
      },
      reconnectDelay: 2500,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        setConnected(true);
        const safeJson = (msg: IMessage) => {
          try {
            return JSON.parse(msg.body);
          } catch {
            return null;
          }
        };

        client.subscribe('/topic/buzzer/state', (m) => {
          const data = safeJson(m);
          if (data) callbacksRef.current.onStateChange?.(data);
        });
        client.subscribe('/topic/buzzer/participants', (m) => {
          const data = safeJson(m);
          if (data) callbacksRef.current.onParticipantChange?.(data);
        });
        client.subscribe('/topic/buzzer/round', (m) => {
          const data = safeJson(m);
          if (data) callbacksRef.current.onRoundChange?.(data);
        });
        client.subscribe('/user/queue/notifications', (m) => {
          const data = safeJson(m);
          if (data) callbacksRef.current.onNotification?.(data);
        });
        if (isAdmin) {
          client.subscribe('/topic/buzzer/events', (m) => {
            const data = safeJson(m);
            if (data) callbacksRef.current.onEvent?.(data);
          });
        }
      },
      onDisconnect: () => setConnected(false),
      onWebSocketClose: () => setConnected(false),
      onStompError: () => setConnected(false),
    });

    client.activate();
    clientRef.current = client;

    return () => {
      client.deactivate();
      clientRef.current = null;
      setConnected(false);
    };
  }, [token, isAdmin]);

  // Send periodic WS heartbeat with activeRoundId so admin table tracks live presence
  useEffect(() => {
    if (!connected || !activeRoundId || !clientRef.current?.connected) return;
    const sendHb = () => {
      try {
        clientRef.current?.publish({
          destination: '/app/heartbeat',
          body: JSON.stringify({ roundId: activeRoundId }),
        });
      } catch {
        // ignore transient disconnect
      }
    };
    sendHb();
    const id = window.setInterval(sendHb, 15000);
    return () => window.clearInterval(id);
  }, [connected, activeRoundId]);

  return { connected };
}
