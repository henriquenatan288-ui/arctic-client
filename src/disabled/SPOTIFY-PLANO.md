# Spotify (PC + celular) - plano e estado

Estado: SpotifyApi.java.txt escrito, NUNCA compilado. Nada integrado. Mover para src/main/java/com/witch/music/SpotifyApi.java ao retomar.

Decisoes:
- Web API do Spotify (nao titulo de janela) para funcionar no celular tambem.
- Login PKCE com ServerSocket local em 127.0.0.1:8888, redirect http://127.0.0.1:8888/callback, scopes user-read-playback-state user-modify-playback-state.
- Config em config/night-spotify.json {clientId, refreshToken} (renomear para card-spotify.json).
- Usuario precisa criar um Client ID gratis em developer.spotify.com/dashboard. Play/pause/next/prev exigem Premium.
- Sem tipo de setting de texto -> usar comandos de cliente.

Faltam:
1. SpotifyModule: loop() chama SpotifyApi.poll() (~3 s) quando connected(); drawHud com artista/titulo/tempo; toggles IntSetting "Play/Pause", "Proxima", "Anterior" (0/1, resetam em onTick) para uso no celular.
2. Comandos: /spotify id <ClientID>, login, link, logout, play, next, prev, status (ClientCommandRegistrationCallback + ClientCommandManager, FabricClientCommandSource.sendFeedback(Component)).
3. Discord Rich Presence (so PC; Android nao tem IPC): DiscordIpc (socket unix discord-ipc-0..9 / pipe no Windows, frames int32 LE op + int32 LE len + JSON, handshake op0 {"v":1,"client_id"}, SET_ACTIVITY op1) + DiscordRpcModule; /discord id <AppID>; IP do servidor oculto por padrao.
APIs ja verificadas: Util.getPlatform().openUri(String), ClientCommandManager.literal/argument.
