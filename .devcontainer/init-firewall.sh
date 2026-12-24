#!/usr/bin/env bash
# Limits outbound traffic to the domains in allowed-domains.txt, then runs the given command.
# Runs as root when the container starts. If a step fails, the container stops instead of running unrestricted.
#
# dnsmasq resolves only the listed domains and adds each address that it returns to an ipset.
# iptables accepts new outbound connections only to that set, the Compose network and Testcontainers ports.
set -euo pipefail

domains_file=/etc/devcontainer-firewall/allowed-domains.txt
dns_log=/var/log/devcontainer-dns.log
docker_dns=127.0.0.11
# Host names on the Compose network. dnsmasq 2.90 does not forward names without a dot unless they are listed.
compose_services=(db s3 coms nats vdyp-backend vdyp-batch)

mapfile -t domains < <(sed -e 's/\r$//' -e 's/#.*//' -e 's/[[:space:]]//g' -e '/^$/d' "$domains_file")
if [ "${#domains[@]}" -eq 0 ]; then
	echo "No domains found in $domains_file" >&2
	exit 1
fi
for domain in "${domains[@]}"; do
	if ! [[ $domain =~ ^[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+$ ]]; then
		echo "Invalid entry in allowed-domains.txt: '$domain'. Use a domain name without a scheme, port, path or wildcard." >&2
		exit 1
	fi
done

ipset create -exist allowed hash:ip
ipset flush allowed

# Only the filter table is changed. Docker's DNS server depends on rules in the nat table.
iptables -P OUTPUT DROP
iptables -F OUTPUT
# Only dnsmasq may query Docker's DNS server, which would otherwise resolve any name.
iptables -A OUTPUT -d "$docker_dns" -m owner --uid-owner dnsmasq -j ACCEPT
iptables -A OUTPUT -d "$docker_dns" -j REJECT
iptables -A OUTPUT -o lo -j ACCEPT
iptables -A OUTPUT -m conntrack --ctstate ESTABLISHED,RELATED -j ACCEPT
# The other Compose services.
while read -r subnet; do
	iptables -A OUTPUT -d "$subnet" -j ACCEPT
done < <(ip -4 route show scope link | awk '{print $1}')
# Testcontainers publishes container ports on the Docker host, in the ephemeral range.
host_ip=$(getent ahostsv4 host.docker.internal | awk 'NR == 1 {print $1}')
if [ -n "$host_ip" ]; then
	iptables -A OUTPUT -d "$host_ip" -p tcp --dport 32768:65535 -j ACCEPT
fi
iptables -A OUTPUT -p tcp -m multiport --dports 22,443 -m set --match-set allowed dst -j ACCEPT
iptables -A OUTPUT -j REJECT --reject-with icmp-admin-prohibited

ip6tables -P OUTPUT DROP
ip6tables -F OUTPUT
ip6tables -A OUTPUT -o lo -j ACCEPT
ip6tables -A OUTPUT -m conntrack --ctstate ESTABLISHED,RELATED -j ACCEPT
ip6tables -A OUTPUT -j REJECT

{
	echo "user=dnsmasq"
	echo "no-resolv"
	echo "listen-address=127.0.0.1"
	echo "bind-interfaces"
	echo "log-queries"
	echo "log-facility=$dns_log"
	for service in "${compose_services[@]}"; do
		echo "server=/$service/$docker_dns"
	done
	for domain in "${domains[@]}"; do
		echo "server=/$domain/$docker_dns"
		echo "ipset=/$domain/allowed"
	done
} > /etc/devcontainer-firewall/dnsmasq.conf

dnsmasq --conf-file=/etc/devcontainer-firewall/dnsmasq.conf
# Lets the vscode user see which names were refused.
chmod 644 "$dns_log"
# Docker mounts this file, so it must be overwritten in place.
printf 'nameserver 127.0.0.1\n' > /etc/resolv.conf

echo "Outbound access is limited to ${#domains[@]} domains."
exec "$@"
