package dev.jaidfish.meizhuanglink;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.ErrorResponse;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public class MeizhuangLink extends JavaPlugin implements Listener {
    private JDA jda;

    // need to store these to minimize discord channel rename rate limits :[
    // 2 renames allowed every 10 mins (observed limit)
    private long lastRename = 0;
    private long previousRename = 0;
    private int lastPlayerCount = 0;

    private int lastActivityCount = -1;

    private static final long FIVE_MINUTES = 305_000L;
    private static final long TEN_MINUTES = 610_000L;

    private void sendNotification(String message) {
        // only execute if config entry isnt empty
        String channelId = getConfig().getString("discord.notifications-channel-id");
        if (channelId == null || channelId.isBlank()) return;

        TextChannel channel = jda.getTextChannelById(channelId);
        if (channel == null) {
            getLogger().warning("notifications channel is null!");
        } else {
            channel.sendMessage(message).queue();
        }
    }

    private void updatePlayerList() {
        // only execute if config entry isnt empty
        String channelId = getConfig().getString("discord.status-channel-id");
        if (channelId == null || channelId.isBlank()) return;

        StringBuilder builder = new StringBuilder();
        builder.append("**players currently online:** ")
                .append(getServer().getOnlinePlayers().size())
                .append(" / ")
                .append(getServer().getMaxPlayers())
                .append("\n");
        for (Player player : getServer().getOnlinePlayers()) {
            builder.append("`").append(player.getName()).append("` ");
        }
        String message = builder.toString();

        TextChannel channel = jda.getTextChannelById(channelId);
        if (channel == null) {
            getLogger().warning("status channel is null!");
        } else {
            String messageId = getConfig().getString("discord.status-message-id");
            // if exists edit message, otherwise send new one in channel and save its id on the main thread
            if (messageId == null || messageId.isBlank()) {
                channel.sendMessage(message).queue(sentMessage -> {
                    getServer().getScheduler().runTask(this, () -> {
                        getConfig().set("discord.status-message-id", sentMessage.getId());
                        saveConfig();
                    });
                });
            } else {
                channel.editMessageById(messageId, message).queue(null, error -> {
                    // if editing the message throws UNKNOWN_MESSAGE error, reset the message id to blank in config
                    // and call updatePlayerList again. this makes sure it wont break if someone deletes the status message
                    if (error instanceof ErrorResponseException e
                            && e.getErrorResponse() == ErrorResponse.UNKNOWN_MESSAGE) {
                        getServer().getScheduler().runTask(this, () -> {
                            getConfig().set("discord.status-message-id", "");
                            updatePlayerList();
                        });
                    }
                });
            }
        }
    }

    private void updateVoiceChannel() {
        // only execute if config entry isnt empty
        String channelId = getConfig().getString("discord.voice-channel-id");
        if (channelId == null || channelId.isBlank()) return;

        int playerCount = getServer().getOnlinePlayers().size();
        int maxPlayers = getServer().getMaxPlayers();
        String message = "players currently online: " + playerCount + "/" + maxPlayers;

        VoiceChannel channel = jda.getVoiceChannelById(channelId);
        if (channel == null) return;
        if (channel.getName().equals(message)) {
            lastPlayerCount = playerCount;
            return;
        }

        long now = System.currentTimeMillis();
        boolean firstJoin = lastPlayerCount == 0 && playerCount > 0;
        boolean lastLeave = lastPlayerCount > 0 && playerCount == 0;
        // never request more than 2 renames per 10 minutes
        if (now - previousRename < TEN_MINUTES) {
            getLogger().info("voice channel rename cooldown active");
            return;
        }
        // prioritize first join and last leave
        if (!firstJoin && !lastLeave && now - lastRename < FIVE_MINUTES) return;

        previousRename = lastRename;
        lastRename = now;
        lastPlayerCount = playerCount;

        channel.getManager().setName(message).queue();
    }

    private void updateActivity() {
        int playerCount = getServer().getOnlinePlayers().size();
        int maxPlayers = getServer().getMaxPlayers();

        if (playerCount == lastActivityCount) return;

        jda.getPresence().setActivity(
                Activity.customStatus(playerCount + "/" + maxPlayers + " players online")
        );
        lastActivityCount = playerCount;
    }

    private void updateStatus() {
        updatePlayerList();
        updateVoiceChannel();
    }

    @Override
    public void onEnable() {
        getLogger().info("meizhuanglink enabled!");

        // retrieve token and initialize jda
        saveDefaultConfig();
        String token = getConfig().getString("discord.bot-token");
        if (token == null || token.isBlank()) {
            getLogger().warning("null or blank discord token!");
            return;
        }
        jda = JDABuilder.createLight(token)
                // add listener to call updateStatus since jda connects asynchronously
                .addEventListeners(new ListenerAdapter() {
                    @Override
                    public void onReady(ReadyEvent event) {
                        getServer().getScheduler().runTask(
                                MeizhuangLink.this,
                                MeizhuangLink.this::updateStatus
                        );
                    }
                })
                .build();

        getServer().getPluginManager().registerEvents(this, this);

        // every 300 ticks attempt updateVoiceChannel
        getServer().getScheduler().runTaskTimer(this, () -> {
            if (jda.getStatus() == JDA.Status.CONNECTED) {
                updateVoiceChannel();
            }
        }, 300L, 300L);

        // every 100 ticks attempt updateActivity
        getServer().getScheduler().runTaskTimer(this, () -> {
            if (jda.getStatus() == JDA.Status.CONNECTED) {
                updateActivity();
            }
        }, 100L, 100L);
    }

    @Override
    public void onDisable() {
        getLogger().info("meizhuanglink disabled!");

        if (jda != null) {
            jda.shutdown();
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        String playerName = event.getPlayer().getName();
        int playerCount = getServer().getOnlinePlayers().size();
        int maxPlayers = getServer().getMaxPlayers();

        String message = "`" + playerName + "` has entered my palace . . . (" + playerCount + "/" + maxPlayers + " online)";
        sendNotification(message);

        updateStatus();
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        String playerName = event.getPlayer().getName();
        int playerCount = getServer().getOnlinePlayers().size() - 1;
        int maxPlayers = getServer().getMaxPlayers();

        String message = "`" + playerName + "` has left my palace . . . (" + playerCount + "/" + maxPlayers + " online)";
        sendNotification(message);

        // schedule updateStatus for next server tick so that the player list will be updated
        getServer().getScheduler().runTask(this, () -> {
            updateStatus();
        });
    }
}
