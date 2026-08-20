import { createClient } from 'npm:@supabase/supabase-js@2.45.0'
import { JWT } from 'npm:google-auth-library@9.14.1'

/**
 * Hardened Edge Function for ECHO Push Delivery
 *
 * Supports:
 * 1. Single User Mode: Authenticated Android users (via Authorization: Bearer JWT)
 * 2. System/pg_net Mode: Service-to-service calls (via apikey header)
 */

const corsHeaders = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type',
}

Deno.serve(async (req) => {
  if (req.method === 'OPTIONS') {
    return new Response('ok', { headers: corsHeaders })
  }

  try {
    const supabaseUrl = Deno.env.get('SUPABASE_URL')
    const anonKey = Deno.env.get('SUPABASE_ANON_KEY')
    const serviceRoleKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')
    const firebaseSecret = Deno.env.get('FIREBASE_SERVICE_ACCOUNT')
    const internalNotificationKey = Deno.env.get('INTERNAL_NOTIFICATION_API_KEY')

    if (!supabaseUrl || !anonKey || !serviceRoleKey || !firebaseSecret || !internalNotificationKey) {
      console.error('CRITICAL: Server configuration missing')
      const missing = []
      if (!supabaseUrl) missing.push('SUPABASE_URL')
      if (!anonKey) missing.push('SUPABASE_ANON_KEY')
      if (!serviceRoleKey) missing.push('SUPABASE_SERVICE_ROLE_KEY')
      if (!firebaseSecret) missing.push('FIREBASE_SERVICE_ACCOUNT')
      if (!internalNotificationKey) missing.push('INTERNAL_NOTIFICATION_API_KEY')

      return new Response(JSON.stringify({ error: 'Internal Server Configuration Error', missing }), {
        status: 500,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      })
    }

    // 1. Authentication & Identity Resolution
    const authHeader = req.headers.get('Authorization')?.trim()
    const apiKeyHeader = req.headers.get('apikey')?.trim()

    let isAdmin = false
    let callerUserId: string | null = null

    // Logic:
    // 1. If apikey header is present, it MUST match the internal notification key. No JWT parsing.
    // 2. Otherwise, if Authorization header matches service role key exactly, it's admin.
    // 3. Otherwise, if Authorization header exists, try verifying as a User JWT.

    if (apiKeyHeader) {
      if (apiKeyHeader === internalNotificationKey) {
        isAdmin = true
        console.log('Authenticated via apikey header (System Mode)')
      } else {
        return new Response(JSON.stringify({ error: 'Unauthorized: Invalid API Key' }), { status: 401, headers: corsHeaders })
      }
    } else if (authHeader === `Bearer ${serviceRoleKey}`) {
      isAdmin = true
      console.log('Authenticated via Service Role token (Admin Mode)')
    } else if (authHeader?.startsWith('Bearer ')) {
      // Standard User Auth: Verify JWT
      const authClient = createClient(supabaseUrl, anonKey, { global: { headers: { Authorization: authHeader } } })
      const { data: { user }, error: authError } = await authClient.auth.getUser()
      if (authError || !user) {
        console.error('JWT verification failed:', authError?.message)
        return new Response(JSON.stringify({ error: 'Unauthorized: Invalid JWT' }), { status: 401, headers: corsHeaders })
      }
      callerUserId = user.id
      console.log('Authenticated via User JWT')
    } else {
      return new Response(JSON.stringify({ error: 'Unauthorized: Missing credentials' }), { status: 401, headers: corsHeaders })
    }

    // 2. Parse Payload
    let bodyJson: any = {}
    try { bodyJson = await req.json() } catch { }

    // Webhook detection (pg_net triggers)
    const isWebhook = bodyJson.type === 'INSERT' && bodyJson.table === 'echos'
    const record = isWebhook ? bodyJson.record : null

    let title = bodyJson.title || 'ECHO'
    let bodyText = bodyJson.body || 'Notification received!'
    let customData = bodyJson.data || {}
    let targetUserIds: string[] = []

    const adminClient = createClient(supabaseUrl, serviceRoleKey)

    if (isWebhook && record && isAdmin) {
      // --- AUTOMATIC NEARBY NOTIFICATION LOGIC ---
      console.log(`Processing pg_net trigger for Echo: ${record.id}`)

      const { data: recipients, error: rpcError } = await adminClient.rpc('get_nearby_notification_recipients', {
        p_creator_id: record.user_id,
        p_latitude: record.latitude,
        p_longitude: record.longitude,
        p_radius_meters: 5000
      })

      if (rpcError) throw rpcError

      targetUserIds = recipients.map((r: any) => r.user_id)
      title = 'New Echo!'
      bodyText = 'Someone posted a new echo near you.'
      customData = { type: 'new_echo', echo_id: record.id }
    } else {
      // --- MANUAL / USER REQUEST LOGIC ---
      if (isAdmin && bodyJson.user_ids) {
        targetUserIds = bodyJson.user_ids
      } else if (isAdmin && bodyJson.user_id) {
        targetUserIds = [bodyJson.user_id]
      } else if (callerUserId) {
        targetUserIds = [callerUserId]
      }
    }

    if (targetUserIds.length === 0) {
      return new Response(JSON.stringify({ success: true, message: 'No targets' }), { status: 200, headers: corsHeaders })
    }

    // 3. Fetch Device Tokens
    const { data: tokens, error: dbError } = await adminClient
      .from('device_tokens')
      .select('token, user_id')
      .in('user_id', targetUserIds)
      .eq('platform', 'ANDROID')

    if (dbError || !tokens || tokens.length === 0) {
      return new Response(JSON.stringify({ error: 'No device tokens found' }), { status: 404, headers: corsHeaders })
    }

    // 4. Firebase Authentication
    let serviceAccount
    try {
      serviceAccount = JSON.parse(firebaseSecret)
    } catch {
      serviceAccount = JSON.parse(atob(firebaseSecret))
    }

    const privateKey = serviceAccount.private_key.replace(/\\n/g, '\n')
    const jwtClient = new JWT({
      email: serviceAccount.client_email,
      key: privateKey,
      scopes: ['https://www.googleapis.com/auth/firebase.messaging'],
    })

    const accessToken = await jwtClient.getAccessToken()
    const projectId = serviceAccount.project_id

    // 5. Parallel Delivery Loop
    const results = await Promise.all(tokens.map(async (tokenEntry) => {
      try {
        const fcmResponse = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'Authorization': `Bearer ${accessToken.token}`,
          },
          body: JSON.stringify({
            message: {
              token: tokenEntry.token,
              notification: { title, body: bodyText },
              data: customData,
            },
          }),
        })

        const resJson = await fcmResponse.json()
        if (!fcmResponse.ok && resJson.error?.status === 'UNREGISTERED') {
          await adminClient.from('device_tokens').delete().eq('token', tokenEntry.token).eq('user_id', tokenEntry.user_id)
        }
        return { success: fcmResponse.ok, user_id: tokenEntry.user_id }
      } catch (e) {
        console.error(`FCM fetch error for user ${tokenEntry.user_id}:`, e.message)
        return { success: false, user_id: tokenEntry.user_id }
      }
    }))

    return new Response(JSON.stringify({ success: true, delivered_count: results.filter(r => r.success).length }), {
      status: 200,
      headers: corsHeaders
    })

  } catch (err) {
    console.error('Edge Function Error:', err.message)
    return new Response(JSON.stringify({ error: 'Internal Server Error', message: err.message }), {
      status: 500,
      headers: corsHeaders
    })
  }
})
