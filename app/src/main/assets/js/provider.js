(function() {
    const _callbacks = new Map();

    const provider = {
        isMetaMask: true,
        selectedAddress: null,
        chainId: null,          // 建议初始化时由 Kotlin 注入真实值
        networkVersion: null,   // 建议初始化时由 Kotlin 注入真实值

        // --- 事件存储与订阅逻辑 ---
        _events: {},
        on: function(event, listener) {
            if (!this._events[event]) this._events[event] = [];
            this._events[event].push(listener);
            console.log(`[Provider] Listener added for: ${event}`);
        },
        removeListener: function(event, listener) {
            if (!this._events[event]) return;
            this._events[event] = this._events[event].filter(l => l !== listener);
        },
        // 供 Kotlin 调用的触发器
        emit: function(event, data) {
            console.log(`[Provider] Emitting event: ${event} with data:`, data);
            // 自动同步内部属性，保证 DApp 读取到最新状态
            if (event === 'chainChanged') this.chainId = data;
            if (event === 'networkChanged') this.networkVersion = data;
            if (event === 'accountsChanged') this.selectedAddress = data[0];

            const listeners = this._events[event] || [];
            listeners.forEach(fn => {
                try { fn(data); } catch (e) { console.error(e); }
            });
        },
        // ------------------------------

        request: async (args) => {
            const { method, params } = args;

            // 所有请求都转发给原生：
            // - 需要用户确认的方法（账户/签名/发交易/切链）由原生弹窗处理；
            // - 其余只读方法由原生转发到 RPC 节点，保证对 DApp 的兼容性
            return new Promise((resolve, reject) => {
                const requestId = Math.random().toString(36).substring(2, 12);
                _callbacks.set(requestId, { resolve, reject, method });

                const payload = {
                    id: requestId,
                    method: method,
                    params: params || []
                };

                if (window.AndroidHost && window.AndroidHost.callNative) {
                    window.AndroidHost.callNative(JSON.stringify(payload));
                } else {
                    reject(new Error("AndroidHost not found"));
                }
            });
        },

        // --- 4. 兼容性旧方法 (很多 DApp 内部断言会检查这些) ---
        sendAsync: function(payload, callback) {
            if (!callback) return this.request(payload);
            this.request(payload)
                .then(result => callback(null, { id: payload.id, jsonrpc: "2.0", result }))
                .catch(err => callback(err));
        },
        send: function(payload, callback) {
            if (typeof callback === 'function') {
                return this.sendAsync(payload, callback);
            }
            // 处理同步调用（如读取 chainId）
            const { method } = payload;
            if (method === 'eth_chainId') return { id: payload.id, jsonrpc: "2.0", result: this.chainId };
            if (method === 'eth_accounts') return { id: payload.id, jsonrpc: "2.0", result: this.selectedAddress ? [this.selectedAddress] : [] };
            return this.request(payload);
        },

        _onResponse: function(requestId, resultData, errorData) {
            const callback = _callbacks.get(requestId);

            console.log(`[Provider] 收到原生回调: ID: ${requestId} 成功数据: ${JSON.stringify(resultData)} 错误数据: ${JSON.stringify(errorData)}`);

            if (!callback) return;
            if (errorData) {
                // 如果是对象则直接传，如果是字符串则解析后再传
                callback.reject(typeof errorData === 'string' ? JSON.parse(errorData) : errorData);
            } else {
                // 同步账户状态，兼容依赖 selectedAddress 的旧 DApp
                if ((callback.method === 'eth_accounts' || callback.method === 'eth_requestAccounts')
                    && Array.isArray(resultData) && resultData.length > 0) {
                    provider.selectedAddress = resultData[0];
                }
                callback.resolve(resultData);
            }
            _callbacks.delete(requestId);
        },

        enable: function() { return this.request({ method: 'eth_requestAccounts' }); }
    };

    window.ethereum = provider;
    // 使用Object.defineProperty防止后续脚本（如AlphaWallet init.js）覆盖window.ethereum
    try {
        Object.defineProperty(window, 'ethereum', {
            value: provider,
            writable: false,
            configurable: false,
            enumerable: true
        });
    } catch(e) {
        // Fallback: 如果defineProperty失败，保留直接赋值的结果
    }
    window.dispatchEvent(new Event('ethereum#initialized'));
})();
