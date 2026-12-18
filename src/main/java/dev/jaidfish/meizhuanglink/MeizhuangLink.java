package dev.jaidfish.meizhuanglink;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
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

    private void sendNotification(String message) {
        String channelId = getConfig().getString("discord.notifications-channel-id");
        TextChannel channel = jda.getTextChannelById(channelId);
        if (channel == null) {
            getLogger().warning("notifications channel is null!");
        } else {
            channel.sendMessage(message).queue();
        }
    }

    private void updatePlayerList() {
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

        String channelId = getConfig().getString("discord.status-channel-id");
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
                // add listener to call updatePlayerList since jda connects asynchronously
                .addEventListeners(new ListenerAdapter() {
                    @Override
                    public void onReady(ReadyEvent event) {
                        getServer().getScheduler().runTask(
                                MeizhuangLink.this,
                                MeizhuangLink.this::updatePlayerList
                        );
                    }
                })
                .build();

        getServer().getPluginManager().registerEvents(this, this);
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

        updatePlayerList();
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        String playerName = event.getPlayer().getName();
        int playerCount = getServer().getOnlinePlayers().size() - 1;
        int maxPlayers = getServer().getMaxPlayers();

        String message = "`" + playerName + "` has left my palace . . . (" + playerCount + "/" + maxPlayers + " online)";
        sendNotification(message);

        // schedule updatePlayerList for next server tick so that the player list will be updated
        getServer().getScheduler().runTask(this, () -> {
            updatePlayerList();
        });
    }
}
