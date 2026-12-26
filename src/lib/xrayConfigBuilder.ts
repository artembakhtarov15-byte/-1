import type { VlessProfile, XrayRuntimeOptions } from './types';

function toBool(value: string | undefined): boolean {
  return value?.toLowerCase() === 'true';
}

export const defaultXrayOptions: XrayRuntimeOptions = {
  socksPort: 10808,
  socksAuthEnabled: false,
  socksUsername: '',
  socksPassword: '',
  socksAddress: '127.0.0.1',
  sniffing: true,
  logLevel: 'warning',
  muxEnabled: false,
  lanViaProxy: false,
};

export function buildXrayConfig(
  profile: VlessProfile,
  options: XrayRuntimeOptions = defaultXrayOptions
): string {
  const params = profile.params;
  const security = params.security || 'none';
  const network = params.type || 'tcp';
  const serverName = params.sni || params.host || profile.host;
  const fingerprint = params.fp?.trim() || undefined;
  const alpn = (params.alpn || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);

  const outbound: Record<string, unknown> = { tag: 'proxy' };

  if (profile.protocol === 'vmess') {
    outbound.protocol = 'vmess';
    outbound.settings = {
      vnext: [
        {
          address: profile.host,
          port: profile.port,
          users: [
            {
              id: profile.uuid,
              alterId: 0,
              security: params.cipher || 'auto',
            },
          ],
        },
      ],
    };
  } else if (profile.protocol === 'trojan') {
    outbound.protocol = 'trojan';
    outbound.settings = {
      servers: [
        {
          address: profile.host,
          port: profile.port,
          password: params.password || profile.uuid,
        },
      ],
    };
  } else if (profile.protocol === 'shadowsocks') {
    outbound.protocol = 'shadowsocks';
    outbound.settings = {
      servers: [
        {
          address: profile.host,
          port: profile.port,
          method: params.method || 'aes-256-gcm',
          password: params.password || profile.uuid,
        },
      ],
    };
  } else if (profile.protocol === 'hysteria2' || profile.protocol === 'hysteria') {
    outbound.protocol = profile.protocol;
    outbound.settings = {
      servers: [
        {
          address: profile.host,
          port: profile.port,
          password: params.password || profile.uuid,
          sni: params.sni || profile.host,
          insecure: toBool(params.insecure),
        },
      ],
    };
  } else {
    const user: Record<string, unknown> = {
      id: profile.uuid,
      encryption: params.encryption || 'none',
    };
    if (params.flow?.trim()) user.flow = params.flow.trim();
    outbound.protocol = 'vless';
    outbound.settings = {
      vnext: [
        {
          address: profile.host,
          port: profile.port,
          users: [user],
        },
      ],
    };
  }

  const streamSettings: Record<string, unknown> = {
    network,
    security,
  };

  if (security === 'tls') {
    const tlsSettings: Record<string, unknown> = {
      serverName,
      allowInsecure: toBool(params.allowInsecure),
    };
    if (fingerprint) tlsSettings.fingerprint = fingerprint;
    if (alpn.length > 0) tlsSettings.alpn = alpn;
    streamSettings.tlsSettings = tlsSettings;
  } else if (security === 'reality') {
    const realitySettings: Record<string, unknown> = { serverName };
    if (fingerprint) realitySettings.fingerprint = fingerprint;
    if (params.pbk?.trim()) realitySettings.publicKey = params.pbk.trim();
    if (params.sid?.trim()) realitySettings.shortId = params.sid.trim();
    if (params.spiderX?.trim()) realitySettings.spiderX = params.spiderX.trim();
    streamSettings.realitySettings = realitySettings;
  }

  if (network === 'ws') {
    const wsHeaders: Record<string, string> = {};
    if (params.host?.trim()) wsHeaders.Host = params.host.trim();
    streamSettings.wsSettings = {
      path: params.path || '/',
      headers: wsHeaders,
    };
  } else if (network === 'grpc') {
    streamSettings.grpcSettings = {
      serviceName: params.serviceName || '',
      multiMode: params.mode === 'multi',
    };
  } else if (network === 'xhttp') {
    streamSettings.xhttpSettings = {
      path: params.path || '/',
    };
  } else if (network === 'tcp') {
    const headerType = params.headerType || 'none';
    if (headerType !== 'none') {
      streamSettings.tcpSettings = {
        header: { type: headerType },
      };
    }
  }

  outbound.streamSettings = streamSettings;
  if (options.muxEnabled) {
    outbound.mux = { enabled: true, concurrency: -1 };
  }

  const socksSettings: Record<string, unknown> = {
    auth: options.socksAuthEnabled ? 'password' : 'noauth',
    udp: true,
  };
  if (options.socksAuthEnabled) {
    socksSettings.accounts = [
      { user: options.socksUsername, pass: options.socksPassword },
    ];
  }

  const inbound = {
    tag: 'socks-in',
    listen: options.socksAddress,
    port: options.socksPort,
    protocol: 'socks',
    settings: socksSettings,
    sniffing: {
      enabled: options.sniffing,
      destOverride: ['http', 'tls', 'quic'],
    },
  };

  const routingRules: Array<Record<string, unknown>> = [];
  if (!options.lanViaProxy) {
    routingRules.push({
      type: 'field',
      ip: ['10.0.0.0/8', '127.0.0.0/8', '192.168.0.0/16', '172.16.0.0/12'],
      outboundTag: 'direct',
    });
  }
  routingRules.push(
    { type: 'field', network: 'tcp', outboundTag: 'proxy' },
    { type: 'field', network: 'udp', outboundTag: 'proxy' }
  );

  const config = {
    log: { loglevel: options.logLevel.toLowerCase() },
    dns: {
      servers: ['1.1.1.1', '8.8.8.8'],
      queryStrategy: 'UseIPv4',
    },
    inbounds: [inbound],
    outbounds: [outbound, { protocol: 'freedom', tag: 'direct' }],
    routing: {
      domainStrategy: 'IPIfNonMatch',
      rules: routingRules,
    },
  };

  return JSON.stringify(config, null, 2);
}
