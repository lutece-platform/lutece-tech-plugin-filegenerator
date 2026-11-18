/*
 * Copyright (c) 2002-2025, City of Paris
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *
 *  1. Redistributions of source code must retain the above copyright notice
 *     and the following disclaimer.
 *
 *  2. Redistributions in binary form must reproduce the above copyright notice
 *     and the following disclaimer in the documentation and/or other materials
 *     provided with the distribution.
 *
 *  3. Neither the name of 'Mairie de Paris' nor 'Lutece' nor the names of its
 *     contributors may be used to endorse or promote products derived from
 *     this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * License 1.0
 */
package fr.paris.lutece.plugins.filegenerator.web.admin;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import fr.paris.lutece.portal.service.daemon.AppDaemonService;
import org.apache.commons.lang3.StringUtils;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletRequest;

import fr.paris.lutece.plugins.filegenerator.business.TemporaryFile;
import fr.paris.lutece.plugins.filegenerator.business.TemporaryFileHome;
import fr.paris.lutece.plugins.filegenerator.service.TemporaryFileService;
import fr.paris.lutece.portal.service.admin.AccessDeniedException;
import fr.paris.lutece.portal.service.file.FileService;
import fr.paris.lutece.portal.service.file.IFileStoreServiceProvider;
import fr.paris.lutece.portal.service.i18n.I18nService;
import fr.paris.lutece.portal.service.message.AdminMessage;
import fr.paris.lutece.portal.service.message.AdminMessageService;
import fr.paris.lutece.portal.service.security.SecurityTokenService;
import fr.paris.lutece.portal.service.template.AppTemplateService;
import fr.paris.lutece.portal.service.util.AppPropertiesService;
import fr.paris.lutece.portal.util.mvc.admin.MVCAdminJspBean;
import fr.paris.lutece.portal.util.mvc.admin.annotations.Controller;
import fr.paris.lutece.portal.util.mvc.commons.annotations.View;
import fr.paris.lutece.util.html.HtmlTemplate;
import fr.paris.lutece.util.url.UrlItem;

/**
 * This class provides the user interface to list temporary files
 */
@RequestScoped
@Named
@Controller( controllerJsp = "ManageMyFiles.jsp", controllerPath = "jsp/admin/plugins/filegenerator/", right = "VIEW_TEMP_FILES" )
public class TemporaryFilesJspBean extends MVCAdminJspBean
{
    private static final long serialVersionUID = 2823024035296798126L;

    // Rights
    public static final String VIEW_TEMP_FILES = "VIEW_TEMP_FILES";

    // Parameter
    public static final String PARAMETER_FILE_ID = "file_id";

    // View
    private static final String VIEW_MY_FILES = "view_myFiles";
    private static final String VIEW_CONFIRM_DELETE_FILE = "confirmDeleteFile";

    // Jsp
    private static final String JSP_DO_DELETE_FILE = "jsp/admin/plugins/filegenerator/DoDeleteTemporaryFile.jsp";

    // Templates
    private static final String TEMPLATE_TEMPORARY_FILES = "admin/plugins/filegenerator/manage_temporary_files.html";
    private static final String PROPERTY_TITLE_MANAGE_FILES_SYSTEM = "filegenerator.manage_temporary_files.pageTitle";
    private static final String PROPERTY_MSG_DAYS_DELETE = "filegenerator.manage_temporary_files.help";

    // Marks
    private static final String MARK_FILES = "files_list";
    private static final String MARK_DAYS_DELETE = "msg_days_before_delete";
    private static final String MARK_DOWNLOAD_LINKS = "download_links_map";

    // Messages
    private static final String MESSAGE_FILE_ACCESS_DENIED = "Access Denied to this file";
    private static final String MESSAGE_CONFIRM_DELETE_FILE = "filegenerator.message.confirmDeleteFile";
    private static final String MESSAGE_FILE_NOT_FOUND = "filegenerator.message.fileNotFound";
    public static final String TEMPORARYFILES_DAEMON_KEY = "temporaryfilesDaemon";

    @Inject
    private TemporaryFileService _temporaryFileService;

    @Inject
    @Named( "filegenerator.fileStoreServiceProvider" )
    private IFileStoreServiceProvider _fileStoreServiceProvider;
    
    @View( value = VIEW_MY_FILES, defaultView = true )
    public String getTemporaryFiles( HttpServletRequest request )
    {
        setPageTitleProperty( PROPERTY_TITLE_MANAGE_FILES_SYSTEM );
        List<TemporaryFile> listFiles = TemporaryFileHome.findByUser( getUser( ) );
        Map<String, Object> model = new HashMap<>( );
        model.put( MARK_FILES, listFiles );

        boolean isDeleteFileDeamonActivated =  AppDaemonService.isDaemonRunning(TEMPORARYFILES_DAEMON_KEY);

        if( isDeleteFileDeamonActivated )
        {
            String daysBeforeDelete = AppPropertiesService.getProperty( "daemon.temporaryfilesDaemon.days.defore.delete", "30" );
            String message = I18nService.getLocalizedString( PROPERTY_MSG_DAYS_DELETE, new String [ ] {
                    daysBeforeDelete
            }, getLocale( ) );
            model.put( MARK_DAYS_DELETE, message );
        }


        Map<String, String> mapDownloadLinks = new HashMap<>( );
        for ( TemporaryFile temporaryFile : listFiles )
        {
            Map<String, String> additionnalData = new HashMap<>( );
            additionnalData.put( FileService.PARAMETER_RESOURCE_ID, String.valueOf( temporaryFile.getIdFile( ) ) );
            mapDownloadLinks.put( String.valueOf( temporaryFile.getIdFile( ) ),
                    _fileStoreServiceProvider.getFileDownloadUrlBO( temporaryFile.getIdPhysicalFile( ), additionnalData ) );
        }
        model.put( MARK_DOWNLOAD_LINKS, mapDownloadLinks );

        HtmlTemplate template = AppTemplateService.getTemplate( TEMPLATE_TEMPORARY_FILES, getLocale( ), model );

        return getAdminPage( template.getHtml( ) );
    }

    /**
     * Gets the confirmation of the deletion of a file
     * 
     * @param request
     *            the request
     * @return the confirmation message, or a message if the file does not exist
     * @throws AccessDeniedException
     *             if the file belongs to another user
     */
    @View( VIEW_CONFIRM_DELETE_FILE )
    public String getConfirmDeleteFile( HttpServletRequest request ) throws AccessDeniedException
    {
        TemporaryFile file = findFileOfUser( request );

        if ( file == null )
        {
            return redirect( request, AdminMessageService.getMessageUrl( request, MESSAGE_FILE_NOT_FOUND, AdminMessage.TYPE_STOP ) );
        }

        UrlItem url = new UrlItem( JSP_DO_DELETE_FILE );
        url.addParameter( PARAMETER_FILE_ID, file.getIdFile( ) );
        url.addParameter( SecurityTokenService.PARAMETER_TOKEN, getSecurityTokenService( ).getToken( request, JSP_DO_DELETE_FILE ) );

        return redirect( request, AdminMessageService.getMessageUrl( request, MESSAGE_CONFIRM_DELETE_FILE, new Object [ ] {
                file.getTitle( )
        }, url.getUrl( ), AdminMessage.TYPE_CONFIRMATION ) );
    }

    /**
     * Deletes a file, after the confirmation (security token)
     * 
     * @param request
     *            the request
     * @return the URL of the list of the files, or of a message if the file does not exist
     * @throws AccessDeniedException
     *             if the security token is invalid or if the file belongs to another user
     * @throws IOException
     *             if the file cannot be removed
     */
    public String doDeleteFile( HttpServletRequest request ) throws AccessDeniedException, IOException
    {
        if ( !getSecurityTokenService( ).validate( request, JSP_DO_DELETE_FILE ) )
        {
            throw new AccessDeniedException( ERROR_INVALID_TOKEN );
        }

        TemporaryFile file = findFileOfUser( request );

        if ( file == null )
        {
            return AdminMessageService.getMessageUrl( request, MESSAGE_FILE_NOT_FOUND, AdminMessage.TYPE_STOP );
        }

        _temporaryFileService.removeTemporaryFile( file );

        return getViewUrl( VIEW_MY_FILES );
    }

    /**
     * Finds the file designated by the request
     * 
     * @param request
     *            the request
     * @return the file, or null if the id is not valid or if the file does not exist
     * @throws AccessDeniedException
     *             if the file belongs to another user
     */
    private TemporaryFile findFileOfUser( HttpServletRequest request ) throws AccessDeniedException
    {
        String strId = request.getParameter( PARAMETER_FILE_ID );

        if ( !StringUtils.isNumeric( strId ) || strId.length( ) > 9 )
        {
            return null;
        }

        TemporaryFile file = TemporaryFileHome.findByPrimaryKey( Integer.parseInt( strId ) );

        if ( file != null && ( file.getUser( ) == null || file.getUser( ).getUserId( ) != getUser( ).getUserId( ) ) )
        {
            throw new AccessDeniedException( MESSAGE_FILE_ACCESS_DENIED );
        }

        return file;
    }
}
